# ShopStream: A Distributed E-Commerce Platform

## Semester Project - Design Report

**University of Miskolc**
Faculty of Mechanical Engineering and Informatics
Development of Distributed Web Applications

**Author:** Jiao Zichen (Neptun: VR0PCL)
**Lecturer:** Fadi Atallah
**Submission:** 4 December 2026
**Repository:** https://github.com/StrenJiao/shopstream

\pagebreak

## Contents

1. Project summary
2. System architecture
3. Step 1 - Docker, MySQL and the first two services
4. Step 2 - Kafka and the asynchronous order lifecycle
5. Step 3 - Elasticsearch and the product read model
6. Step 4 - Redis carts and product caching
7. Step 5 - Spring Cloud discovery, configuration, Feign and gateway
8. Problems I ran into and how I fixed them
9. Testing and results
10. What I learned
Appendix A - API reference
Appendix B - Event examples
Appendix C - Fifteen-minute demo plan
Appendix D - Screenshot and submission checklist

\pagebreak

## 1. Project summary

For this project I built ShopStream, a small e-commerce system made of five Spring Boot services. I followed the five steps from the brief and kept adding to the same system: Docker first, then Kafka, Elasticsearch, Redis and finally Spring Cloud. The finished stack has product, order, cart, search and notification services, plus Kafka, Elasticsearch, Redis, one MySQL per data-owning service, Eureka, Config Server and a gateway.

The rule I kept through all five steps was that each service owns its data. product-service is the only service that writes products and stock; order-service writes orders; cart-service writes the Redis cart keys; search-service only keeps a search index that it rebuilds from Kafka. Services use Feign for synchronous calls and Kafka events for asynchronous work. Only the gateway is published on the host, so every client request goes through it.

I start the whole system with `docker compose up -d --build`. The repository is a Maven multi-module project on Java 21, Spring Boot 4.0.10 and Spring Cloud 2025.1.5. It contains eleven unit tests, and I also ran a full Compose smoke test through the gateway. The rest of the report explains the decisions I made, especially the less obvious ones: how I made stock reservation idempotent, how checkout decides when to clear the cart, when the product cache is evicted, and how I ordered the containers at startup.

## 2. System architecture

![Figure 1 - ShopStream deployment view](architecture.png)

*Figure 1. The gateway is the only public service. Eureka and Config form the control plane; Kafka, Redis, Elasticsearch and the two MySQL instances form the data and messaging layer.*

The request path is deliberately short:

```
Client -> api-gateway:8080 -> lb://service-name -> service instance
```

The event path is asynchronous and does not block the HTTP response:

```
order-service  --OrderPlaced-->  order-events  -->  product-service
product-service  --StockReserved / StockRejected-->  inventory-events  -->  order-service
order-service  --Confirmed / Rejected-->  order-events  -->  notification-service
```

### 2.1 Services and responsibilities

| Service | Internal port | Responsibility | Owns |
|---|---:|---|---|
| api-gateway | 8080 (published) | Routing, `StripPrefix`, request id | nothing |
| product-service | 8081 | Product CRUD, stock reservation, cache | product-db, stock |
| order-service | 8082 | Order creation, pricing, state machine | order-db |
| search-service | 8083 | Product search and filters | products index |
| cart-service | 8084 | Cart CRUD and checkout | Redis cart keys |
| notification-service | 8085 | Customer "e-mail" log for final states | nothing |
| discovery-server | 8761 | Eureka registry | nothing |
| config-server | 8888 | Central YAML configuration | config-repo |
| Kafka | 9092 | Event backbone, KRaft | topics |
| Elasticsearch | 9200 | Search read model | products index |
| Redis | 6379 | Carts and product cache | carts, products cache |
| product-db / order-db | 3306 | Private relational data | one database each |

### 2.2 Data ownership

The project brief explicitly forbids cross-service database access, so the schema boundary follows the service boundary:

- `product-db.products` and `product-db.processed_orders` belong to product-service;
- `order-db.orders` and `order-db.order_items` belong to order-service;
- Redis keys `carts:*` belong to cart-service;
- Redis keys `products::*` are the product-service cache;
- the Elasticsearch `products` index is a read model owned by search-service and rebuilt from `product-events`.

order-service stores a price snapshot (`unitPrice`) in each order line. This is intentional: an order must keep the price that was valid when it was placed, even if product-service later changes the catalogue price.

### 2.3 Technology and version alignment

The course material uses Spring Boot 4 and Spring Cloud 2025.1, Java 21 and Elasticsearch 9.1. The project therefore pins:

- Java 21 and Maven 3.9.9;
- Spring Boot 4.0.10;
- Spring Cloud 2025.1.5 (the release train whose BOM declares Boot 4.0.10);
- Kafka 4.0 in KRaft mode, Elasticsearch 9.1.0, Redis 8 and MySQL 8.4.

One version detail caused a concrete problem during implementation: in Boot 4 the Kafka auto-configuration lives in the `spring-boot-kafka` module, so a plain `spring-kafka` dependency provides the classes but not the `KafkaTemplate`/listener infrastructure. The services use `spring-boot-starter-kafka`; the shared `common` module keeps only the lightweight `spring-kafka` dependency needed for `NewTopic`.

## 3. Step 1 - Docker, MySQL and the first two services

### 3.1 product-service

product-service exposes the CRUD API required by the brief:

| Method | Path | Meaning |
|---|---|---|
| POST | `/products` | create a product |
| GET | `/products` | list all products |
| GET | `/products/{id}` | read one product (cached) |
| PUT | `/products/{id}` | replace the editable fields |
| DELETE | `/products/{id}` | delete a product |

The entity contains exactly the fields from the specification plus a JPA version column:

```java
@Entity
@Table(name = "products")
public class Product {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String description;
    private String category;
    private BigDecimal price;
    private int stock;
    @Version private long version;
}
```

`BigDecimal` is used for money, not `double`. `@Version` adds optimistic locking for ordinary updates; the stock path uses a stronger pessimistic row lock because two orders may compete for the last unit.

The controller validates the request with `@Valid` and a record:

```java
public record ProductRequest(
    @NotBlank String name,
    String description,
    @NotBlank String category,
    @NotNull @DecimalMin("0.01") BigDecimal price,
    @Min(0) int stock) { }
```

Validation errors become RFC 9457 `ProblemDetail` responses with a `fields` map. A missing product becomes a 404 with a stable problem type.

### 3.2 order-service

A create-order request is a list of product ids and quantities:

```json
{"items": [{"productId": 1, "quantity": 2}]}
```

order-service asks product-service for the current price of every line and computes the total. The order is stored as `PENDING`; stock is deliberately not checked here because stock belongs to product-service and the check is asynchronous. The returned representation contains the generated id, the status, the priced lines, the total and the timestamps.

The database model is `orders` plus `order_items`. `Order` has a `@OneToMany(cascade = ALL, orphanRemoval = true)` collection, and `OrderItem` stores `productId`, `quantity` and the `unitPrice` snapshot. The status transitions are guarded in the entity:

```java
public void confirm() {
    if (status != OrderStatus.PENDING) return;
    status = OrderStatus.CONFIRMED;
    rejectionReason = null;
    updatedAt = Instant.now();
}
```

This guard is the last line of defence against duplicate or out-of-order inventory events. A final order never changes again.

### 3.3 One MySQL per service

The Compose file defines `product-db` and `order-db` as separate MySQL 8.4 containers, each with its own named volume (`product-db-data`, `order-db-data`), database, user and password. The services never share a JDBC URL. `depends_on` with `condition: service_healthy` makes an application wait for `mysqladmin ping`, not merely for the container to be created.

All connection settings are environment variables or Config Server values. Inside a container the host is the Compose service name:

```
jdbc:mysql://product-db:3306/productdb
jdbc:mysql://order-db:3306/orderdb
```

`localhost` would point at the application container itself and is therefore never used in the container configuration. This is the classic Docker networking mistake the first lab warns about.

### 3.4 Dockerfiles

Every service has its own multi-stage Dockerfile. The build stage copies the repository, builds only the needed module and its dependencies, and the runtime stage uses a JRE-only Alpine image and a non-root user:

```dockerfile
FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY . .
RUN mvn -q -pl product-service -am package -DskipTests

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /workspace/product-service/target/product-service-1.0.0.jar app.jar
USER app
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
```

Only `api-gateway` publishes `8080:8080`. MySQL, Kafka, Redis, Elasticsearch and all Spring services are reachable only on the internal `shopstream` bridge network.

## 4. Step 2 - Kafka and the asynchronous order lifecycle

### 4.1 Topics, partitions and keys

| Topic | Partitions | Key | Event types | Producer | Consumers |
|---|---:|---|---|---|---|
| order-events | 3 | orderId | PLACED, CONFIRMED, REJECTED | order-service | product-service, notification-service |
| inventory-events | 3 | orderId | STOCK_RESERVED, STOCK_REJECTED | product-service | order-service, notification-service |
| product-events | 3 | productId | CREATED, UPDATED, DELETED | product-service | search-service |

The topics are declared in a shared `KafkaTopicConfig` with `NewTopic` and `TopicBuilder`, three partitions and one replica. The key is the aggregate id, so all events of one order (or one product) hash to the same partition and preserve their order. The three partitions also allow the two product-service instances to share the `product-service` consumer group.

### 4.2 One event contract per topic

The order topic carries three logical events. Instead of three unrelated classes and polymorphic type headers, the shared module defines one `OrderEvent` record with an `OrderEventType` discriminator:

```java
public record OrderEvent(
    Long orderId,
    OrderEventType type,
    List<OrderLine> items,
    BigDecimal totalAmount,
    String reason,
    Instant occurredAt) { }
```

The same pattern is used for `InventoryEvent` and `ProductEvent`. This has three practical advantages:

1. every consumer can deserialize every message on the topic, even after a replay that contains events it does not act on;
2. the JSON schema is stable and easy to inspect with a console consumer;
3. adding a new event type is an enum change, not a new polymorphic hierarchy.

Kafka uses `JsonSerializer` and `JsonDeserializer`. The producer writes type headers, the consumer trusts only `hu.unimiskolc.dwa.shopstream.common.events`, and the key is always a string. The type header is what lets a listener declare `OrderEvent` without a default type property.

### 4.3 The order state machine

![Figure 2 - Order placement and inventory flow](order-flow.png)

*Figure 2. The HTTP request returns PENDING; the stock decision arrives later on Kafka.*

1. `POST /orders` prices the lines through product-service and saves the order as `PENDING`.
2. order-service publishes `OrderEvent(PLACED)` with key `orderId`.
3. product-service consumes the event in group `product-service`.
4. `StockReservationService` locks the product rows, checks all lines, decrements all lines and writes the processed-order row in one transaction. It then publishes `STOCK_RESERVED` or `STOCK_REJECTED`.
5. order-service consumes `inventory-events` in group `order-service`, applies the outcome only if the order is still `PENDING`, and publishes the final `OrderEvent`.
6. notification-service consumes both topics in group `notification-service` and logs one e-mail for each final status.

### 4.4 Idempotent stock reservation

A naive listener would reduce stock twice if Kafka redelivers `OrderPlaced`. The implementation prevents that with a database ledger and a transaction:

```java
@CacheEvict(cacheNames = "products", allEntries = true)
@Transactional
public StockReservationResult reserve(OrderEvent event) {
    Optional<ProcessedOrder> previous =
        processedOrderRepository.findById(event.orderId());
    if (previous.isPresent()) {
        return previous.get().getOutcome() == RESERVED
            ? StockReservationResult.reserved(List.of())
            : StockReservationResult.rejected(previous.get().getReason());
    }
    // 1. aggregate duplicate product ids
    // 2. SELECT ... FOR UPDATE every product
    // 3. check every line before changing anything
    // 4. decrement all lines
    // 5. save the processed_orders row in the same transaction
}
```

`processed_orders.order_id` is the primary key. The row and the stock changes commit together, so a crash either leaves both or neither. The pessimistic lock (`findByIdForUpdate`) serialises two different orders competing for the same product; the primary key serialises a replay of the same order. A rejection is also recorded, so a replay returns the same reason instead of retrying the reservation.

The end-to-end replay test was executed with a raw Kafka producer: the same `OrderPlaced` event was sent a second time with `__TypeId__` set. product-service logged `Order 5 was already processed as RESERVED - replay ignored`, and the stock stayed at 8. No second decrement happened.

### 4.5 Delivery semantics and error handling

The consumers use the default Kafka acknowledgement mode. If the listener throws, the offset is not committed and the record is delivered again; the idempotency ledger makes that safe. The publisher uses `acks=all` and an idempotent producer. If Kafka is unavailable, the HTTP request still creates the order, but the event future completes exceptionally and the failure is logged; the order stays `PENDING` until the event can be published. This is a deliberate trade-off: the project does not implement a transactional outbox, which would be the next step for strict exactly-once hand-off.

## 5. Step 3 - Elasticsearch and the product read model

### 5.1 Explicit mapping

search-service owns a `products` index. The mapping is declared with annotations, not left to dynamic mapping:

```java
@Document(indexName = "products", createIndex = true)
@Setting(shards = 1, replicas = 0)
public class ProductDocument {
    @Id @Field(type = FieldType.Keyword) private String id;
    @Field(type = FieldType.Text)     private String name;
    @Field(type = FieldType.Text)     private String description;
    @Field(type = FieldType.Keyword)  private String category;
    @Field(type = FieldType.Double)   private Double price;
    @Field(type = FieldType.Integer)  private Integer stock;
}
```

`replicas = 0` keeps a single-node development cluster green. Text fields are analysed for full-text search; category is a keyword for exact filters; price and stock are numeric for range queries.

### 5.2 Keeping the index in sync

product-service publishes `ProductEvent(CREATED/UPDATED/DELETED)` on every catalogue change and on every stock reservation. search-service consumes the topic in its own consumer group and maintains the index:

```java
switch (event.type()) {
    case CREATED, UPDATED -> repository.save(ProductDocument.from(event));
    case DELETED -> repository.findById(String.valueOf(event.productId()))
            .ifPresent(repository::delete);
}
```

Because the group starts at `earliest`, a freshly started search-service replays the topic and rebuilds the index even if it was down during product creation. `save` is an upsert keyed by the product id, so a replay is idempotent. Stock changes are republished as `UPDATED`, which keeps the `stock` field in the index consistent with product-db.

### 5.3 Search API and query construction

`GET /search` accepts:

| Parameter | Meaning |
|---|---|
| `q` | full-text query on name and description |
| `category` | exact category filter |
| `minPrice`, `maxPrice` | optional price range |
| `page`, `size` | paging (size capped at 100) |

The combined query uses `ElasticsearchOperations` and a `CriteriaQuery`. Simple category lookup is also exposed through a derived repository method (`GET /search/category/{category}`), which demonstrates the two styles from the lecture.

```java
Criteria criteria = new Criteria("name").matches(q)
        .or(new Criteria("description").matches(q));
criteria = criteria.and(new Criteria("category").is(category));
criteria = criteria.and(new Criteria("price").greaterThanEqual(minPrice));
SearchHits<ProductDocument> hits =
        operations.search(new CriteriaQuery(criteria, pageable), ProductDocument.class);
```

The actual index mapping produced by Elasticsearch was verified: `name` and `description` are `text`, `category` is `keyword`, `price` is `double`, `stock` is `integer`. A query for `keyboard` returned the seeded product, a category filter returned it, and a price range of 50-100 returned it as well.

## 6. Step 4 - Redis carts and product caching

### 6.1 Cart model and TTL

cart-service stores one Redis hash per user:

```java
@RedisHash("carts")
public class Cart {
    public static final long DEFAULT_TTL_SECONDS = 24 * 60 * 60;
    @Id private String userId;
    private List<CartItem> items = new ArrayList<>();
    @TimeToLive private Long timeToLive = DEFAULT_TTL_SECONDS;
}
```

The TTL is **24 hours**, reset on every cart modification. It is documented here and in the README. A cart that is abandoned for a day disappears automatically, which is the desired behaviour for a shopping cart and avoids an unbounded Redis keyspace.

The API is:

| Method | Path | Meaning |
|---|---|---|
| GET | `/carts/{userId}` | read the cart (empty cart if absent) |
| POST | `/carts/{userId}/items` | add a product or increase its quantity |
| PUT | `/carts/{userId}/items/{productId}` | set a quantity; 0 removes the line |
| DELETE | `/carts/{userId}/items/{productId}` | remove one line |
| DELETE | `/carts/{userId}` | empty the cart |
| POST | `/carts/{userId}/checkout` | turn the cart into an order |

### 6.2 Checkout semantics

The brief says the cart may be cleared only if the order was accepted. Because Kafka makes the final decision asynchronous, cart-service does not delete the cart immediately after the HTTP call. It submits the order, polls `GET /orders/{id}` for up to eight seconds, and then decides:

| Outcome | HTTP | Cart |
|---|---|---|
| order `CONFIRMED` | 201 Created | deleted |
| order `REJECTED` | 409 Conflict | kept |
| still `PENDING` after 8 s | 202 Accepted | kept |
| order-service unreachable | 503 Service Unavailable | kept |

I chose this compromise on purpose. A fire-and-forget checkout would either delete the cart too early or never delete it; a fully event-driven cart would need an additional `order-events` consumer and an order-to-user mapping in Redis. The short poll keeps the API understandable for the demo while respecting the literal requirement. I wrote the trade-off down in the README and in the report.

The verification showed both branches: Alice's checkout returned `201` with `cartCleared: true` and the Redis key disappeared; Bob's oversized cart returned `409` with `cartCleared: false` and the cart was still readable.

### 6.3 Product cache

`GET /products/{id}` is annotated with `@Cacheable(cacheNames = "products", key = "#id")`. The cache is Redis, with a ten-minute TTL from Config Server. Update, delete and stock reservation evict the cache:

```java
@CacheEvict(cacheNames = "products", key = "#id")
@Transactional
public Product update(Long id, ProductRequest request) { ... }

@CacheEvict(cacheNames = "products", allEntries = true)
@Transactional
public StockReservationResult reserve(OrderEvent event) { ... }
```

Stock reservation evicts **all** product entries because one event can touch several products; evicting only one key would leave other stale entries. The cost is a temporarily colder cache after a multi-line order, which is acceptable for this workload.

The cache was verified in Redis: after a read, `products::1` existed with a TTL of about 600 seconds; a `PUT` removed it. A subsequent read repopulated it, and a stock reservation evicted it again.

## 7. Step 5 - Spring Cloud discovery, configuration, Feign and gateway

### 7.1 Eureka

`discovery-server` runs with `@EnableEurekaServer` on 8761. Every service includes the Eureka client and registers under its `spring.application.name`. Compose starts two product-service containers with the same name and the same internal port; because they have different container IPs, Eureka lists two distinct `PRODUCT-SERVICE` instances. The gateway and order-service use `lb://product-service`, so Spring Cloud LoadBalancer alternates between the two.

The registry was inspected through `/eureka/apps/PRODUCT-SERVICE`. During development a subtle problem appeared: `eureka.client.healthcheck.enabled=true` made the instance register as `DOWN` before all health contributors were ready, and Eureka kept that status. Removing the custom health-check handler and relying on the normal heartbeat made the instance `UP`. This is recorded in Section 8 because it is a realistic Spring Cloud pitfall.

![Figure 3 - Eureka dashboard with two product-service instances](screenshots/eureka.png)

*Figure 3. The Eureka dashboard from the running Compose stack. PRODUCT-SERVICE has two UP instances; the other services are registered once.*

### 7.2 Central configuration

`config-server` runs with the `native` profile and serves the `config-repo/` folder. The files are:

| File | Contents |
|---|---|
| `application.yml` | Eureka URL, Kafka bootstrap/serializers/trusted package, Redis host/password, cache TTL, topic names, consumer groups |
| `product-service.yml` | product-db URL, JPA settings |
| `order-service.yml` | order-db URL, JPA settings, Feign timeouts |
| `search-service.yml` | Elasticsearch URI and timeouts |
| `cart-service.yml` | Feign timeouts |
| `notification-service.yml` | port |
| `api-gateway.yml` | the four routes and `StripPrefix` filters |

Every client imports the server with `spring.config.import: optional:configserver:...`. The `optional:` prefix lets a developer start a service for a unit test without a Config Server, while Compose waits for the Config Server health check before starting the clients. Database URLs, Kafka settings and topic names are therefore not hard-coded in Java.

### 7.3 Feign and client-side load balancing

The hard-coded HTTP call from Step 1 was replaced by declarative clients:

```java
@FeignClient(name = "product-service", path = "/products")
public interface ProductClient {
    @GetMapping("/{id}") ProductDto findById(@PathVariable("id") Long id);
}

@FeignClient(name = "order-service", path = "/orders")
public interface OrderClient {
    @PostMapping OrderView create(@RequestBody CreateOrderRequest request);
    @GetMapping("/{id}") OrderView findById(@PathVariable("id") Long id);
}
```

Neither interface contains a host or port. The service name is resolved through Eureka and the load balancer. This is the Step 5 replacement of the Step 1 environment-variable URL; the earlier version existed only to make the first Docker milestone runnable on its own.

### 7.4 Gateway routes and request id

The gateway config uses the Spring Cloud Gateway 5 property prefix:

```yaml
spring:
  cloud:
    gateway:
      server:
        webflux:
          routes:
            - id: product-service
              uri: lb://product-service
              predicates: [Path=/api/products/**]
              filters: [StripPrefix=1]
```

The four routes are `/api/products/**`, `/api/orders/**`, `/api/carts/**` and `/api/search/**`. `StripPrefix=1` removes `/api`, so the downstream controllers keep their natural `/products`, `/orders`, `/carts` and `/search` paths.

`RequestIdFilter` is a `GlobalFilter` with `Ordered.HIGHEST_PRECEDENCE`:

```java
String requestId = request.getHeaders().getFirst("X-Request-Id");
if (!StringUtils.hasText(requestId)) requestId = UUID.randomUUID().toString();
ServerHttpRequest mutated = request.mutate().header("X-Request-Id", requestId).build();
exchange.getResponse().getHeaders().set("X-Request-Id", requestId);
return chain.filter(exchange.mutate().request(mutated).build())
    .doFinally(signal -> log.info("requestId={} {} {} -> {} ({} ms)", ...));
```

The header is forwarded to the downstream service and copied to the response, and the gateway logs the method, path, status and duration. A `curl -i` through the gateway shows the header; the gateway log shows the same value. This is the mechanism used to follow one checkout across the service logs.

## 8. Problems I ran into and how I fixed them

### 8.1 Asynchronous acceptance versus "clear the cart only if accepted"

At first I read this requirement too simply. At the HTTP level, order-service accepts the request with `201 PENDING`; at the business level, the order is accepted only after stock is reserved. Clearing the cart at the first moment would lose the customer's items on a rejection. I used the short poll described in Section 6.2: 201/409/202/503 map to clear/keep/keep/keep. The cost is an eight-second worst case, but the normal path finishes in about a second.

### 8.2 Duplicate Kafka events

Kafka can deliver the same message more than once, so I added two protections:

- product-service's `processed_orders` ledger, written in the same transaction as the stock decrement;
- order-service's status guard, which ignores inventory events for an order that is no longer `PENDING`.

The replay test confirmed both the ledger and the unchanged stock. A second layer for product events is the Elasticsearch upsert keyed by product id.

### 8.3 Cache coherence after stock reservation

A product read is cached, but stock changes asynchronously in the listener, not only in the `PUT` endpoint. If the cache were evicted only on `PUT`, a customer could see stale stock after an order. The listener's `reserve` method therefore uses `@CacheEvict(allEntries = true)`. This is coarser than necessary but correct for multi-line orders. A production system would use a versioned cache key or a per-product eviction loop.

### 8.4 Startup ordering and health checks

A Compose stack with MySQL, Kafka, Elasticsearch, Redis, Eureka, Config and eight JVMs has a non-trivial startup order. The solution combines:

- health checks on MySQL (`mysqladmin ping`), Kafka (`kafka-topics.sh --list`), Elasticsearch (`_cluster/health`) and Redis (`PING`);
- `depends_on` with `condition: service_healthy` for the infrastructure;
- a Config Server health check before the clients;
- a Eureka health check before the clients;
- generous `start_period` values for the JVM services.

The Eureka client health-check handler was removed after it registered services as `DOWN` during startup. Normal Eureka heartbeats are sufficient here and avoid a self-inflicted outage.

### 8.5 The localhost trap

Inside a container, `localhost` is the container itself. The configuration therefore uses Compose service names (`product-db`, `order-db`, `kafka`, `redis`, `elasticsearch`, `discovery-server`, `config-server`) and never `localhost`. The only `localhost` references are in README commands that run on the host and in the local test profile.

### 8.6 Version alignment

Spring Boot 4 modularised auto-configuration. The first build succeeded with a plain `spring-kafka` dependency but the runtime had no `KafkaTemplate`, because the Kafka auto-configuration is in `spring-boot-kafka`. Switching the four Kafka-enabled services to `spring-boot-starter-kafka` fixed the bean wiring. Similarly, Spring Cloud Gateway 5 moved its route properties under `spring.cloud.gateway.server.webflux`; the old prefix starts the gateway but loads no routes. Both problems were caught by running the services, not only by compiling.

## 9. Testing and results

### 9.1 Automated tests

`./mvnw test` runs eleven tests:

| Module | Test | What it proves |
|---|---|---|
| product-service | `StockReservationServiceTest` (4) | all-or-nothing reservation, replay ignored, rejection recorded, duplicate lines aggregated |
| order-service | `OrderTest` (3) | totals, single transition PENDING -> CONFIRMED/REJECTED |
| search-service | `ProductDocumentMappingTest` (1) | explicit text/keyword/double/integer mapping |
| cart-service | `CartTest` (3) | add/increment/remove, zero removes, 24-hour TTL |

I used Mockito for the product tests and configured the subclass mock maker in `src/test/resources/mockito-extensions`. The build completes with `BUILD SUCCESS`.

### 9.2 Full Docker Compose run

I started the real `docker compose up -d --build` stack: MySQL 8.4, Kafka 4.0 KRaft, Elasticsearch 9.1, Redis 8, Eureka, Config Server, two product-service instances and the other services. All 14 containers started; 13 reported `healthy`, and `product-service-2` was `Up` (no separate health check). The gateway answered on `http://localhost:8080` and every application registered with Eureka.

I then ran `scripts/smoke-test.ps1`. It created a product, confirmed an order, checked the stock change, rejected an oversized order, searched the product, checked a confirmed cart checkout and a rejected checkout that kept the cart. It finished with `SMOKE TEST PASSED`.

| Check | Observed result |
|---|---|
| Compose stack | 14 containers; 13 healthy, second product instance `Up` |
| Kafka topics | `order-events`, `inventory-events`, `product-events`: 3 partitions each, replication factor 1 |
| Eureka | two `PRODUCT-SERVICE` instances, both `UP`; `ORDER-SERVICE` registered |
| Gateway health | `UP` |
| Create product | `201 Created`, stock 10 |
| Create order (2 x product) | `201 PENDING`, then `CONFIRMED` after Kafka |
| Stock after confirmation | 8 |
| Oversized order (999) | `REJECTED`, reason "Not enough stock ... available 8", stock unchanged at 8 |
| Search index | `products` green; explicit mapping; document returned |
| Search text/category/range | each returned the seeded product |
| Cart checkout confirmed | `201`, `cartCleared: true`, Redis key deleted |
| Cart checkout rejected | `409`, `cartCleared: false`, cart still readable |
| Redis cart TTL | about 86 000 seconds remaining (24-hour TTL) |
| Notification | `email: order ... was confirmed/rejected - notification sent` |
| Gateway header | `X-Request-Id` present in the response and in the gateway log |
| Kafka idempotency | replay test on the running stack: `already processed as RESERVED - replay ignored`, stock unchanged |

![Figure 4 - Docker Compose containers and Kafka topics](screenshots/compose-kafka.png)

*Figure 4. `docker compose ps` and the three Kafka topics. Only api-gateway publishes 8080; each project topic has three partitions.*

![Figure 5 - Elasticsearch mapping and Redis TTL](screenshots/es-redis.png)

*Figure 5. Elasticsearch mapping from the running stack and the remaining TTL of a rejected cart in Redis.*

![Figure 6 - Notification e-mails and gateway request id](screenshots/notifications-gateway.png)

*Figure 6. notification-service logs for confirmed and rejected orders, followed by a gateway response containing `X-Request-Id`.*

![Figure 7 - Postman confirmed order response](screenshots/postman-order-confirmed.png)

*Figure 7. `GET /api/orders/{{orderId}}` in Postman after Kafka processing returns `200 OK` and status `CONFIRMED`.*

Raw outputs are in `docs/evidence/`; the report screenshots are now complete.

### 9.3 What the tests do not cover

- failure injection while the stack is running (Kafka broker loss, MySQL restart, Redis eviction under load);
- long-running soak/performance tests.

## 10. What I learned

I built ShopStream as one system rather than five separate demos. Docker gave every service its own process and database; Kafka moved stock checking out of the HTTP request; Elasticsearch gave me a search view rebuilt from events; Redis handled carts and product reads; Spring Cloud removed the hard-coded addresses.

Most of my time went into the failure cases rather than the happy path: duplicate Kafka events, a stale product cache, a service that registered before it was ready, and the difference between `201 PENDING` and a confirmed order. I fixed each one in the code and wrote down why. If I continued the project, I would add a transactional outbox, distributed tracing and more failure-injection tests, but the current version covers all five project steps and runs with one command.

## Appendix A - API reference

| Method | Gateway path | Downstream path | Success |
|---|---|---|---|
| GET | `/api/products` | `/products` | 200 |
| GET | `/api/products/{id}` | `/products/{id}` | 200 |
| POST | `/api/products` | `/products` | 201 |
| PUT | `/api/products/{id}` | `/products/{id}` | 200 |
| DELETE | `/api/products/{id}` | `/products/{id}` | 204 |
| POST | `/api/orders` | `/orders` | 201 PENDING |
| GET | `/api/orders/{id}` | `/orders/{id}` | 200 |
| GET | `/api/orders` | `/orders` | 200 |
| GET | `/api/search` | `/search` | 200 |
| GET | `/api/search/category/{category}` | `/search/category/{category}` | 200 |
| GET | `/api/carts/{userId}` | `/carts/{userId}` | 200 |
| POST | `/api/carts/{userId}/items` | `/carts/{userId}/items` | 200 |
| PUT | `/api/carts/{userId}/items/{productId}` | same | 200 |
| DELETE | `/api/carts/{userId}/items/{productId}` | same | 204 |
| DELETE | `/api/carts/{userId}` | same | 204 |
| POST | `/api/carts/{userId}/checkout` | same | 201 / 202 / 409 / 503 |

## Appendix B - Event examples

`OrderEvent` (topic `order-events`, key `orderId`):

```json
{
  "orderId": 5,
  "type": "PLACED",
  "items": [{"productId": 1, "quantity": 2, "unitPrice": 89.90}],
  "totalAmount": 179.80,
  "reason": null,
  "occurredAt": "2026-12-02T22:27:04Z"
}
```

`InventoryEvent` (topic `inventory-events`, key `orderId`):

```json
{
  "orderId": 5,
  "type": "STOCK_RESERVED",
  "reason": null,
  "occurredAt": "2026-12-02T22:27:14Z"
}
```

`ProductEvent` (topic `product-events`, key `productId`):

```json
{
  "productId": 1,
  "type": "UPDATED",
  "name": "Mechanical Keyboard",
  "description": "Hot-swappable",
  "category": "peripherals",
  "price": 89.90,
  "stock": 8,
  "occurredAt": "2026-12-02T22:27:14Z"
}
```

## Appendix C - Fifteen-minute demo plan

| Minutes | Demonstration |
|---:|---|
| 0-1 | `docker compose up -d --build`; explain the one-command goal |
| 1-3 | `docker compose ps`; show only 8080 published; show two product instances in Eureka |
| 3-5 | Create a product with Postman; show MySQL persistence and the named volume |
| 5-8 | Create an order; show PENDING -> CONFIRMED, stock decrease, notification e-mail |
| 8-10 | Create an oversized order; show REJECTED and unchanged stock |
| 10-11 | Replay the OrderPlaced event; show idempotency |
| 11-12 | Search by text/category/price; show the mapping |
| 12-13 | Cart TTL, checkout confirmed, checkout rejected with cart kept |
| 13-14 | Show `X-Request-Id` in the gateway and service logs; explain Feign chain |
| 14-15 | Summarise design decisions and what would be next (outbox, tracing, tests) |

## Appendix D - Screenshot and submission checklist

Screenshots to capture from the Docker Compose environment:

- [ ] `docker compose ps` with all services healthy.
- [ ] Eureka dashboard or `/eureka/apps` showing two `PRODUCT-SERVICE` instances.
- [ ] Postman `POST /api/products` and the 201 response.
- [ ] Postman create order, then `GET /api/orders/{id}` showing `CONFIRMED`.
- [ ] Product `GET` before and after the order, showing the stock change.
- [ ] Oversized order `REJECTED` response.
- [ ] Kafka topic description showing 3 partitions for each topic.
- [ ] Elasticsearch `_mapping` and one search response.
- [ ] Redis `TTL carts:alice` and `KEYS carts*`.
- [ ] notification-service log with the e-mail lines.
- [ ] Gateway response headers with `X-Request-Id` and the matching gateway log.
- [ ] `docker compose logs` for product-service showing `Reserved stock` and `Published`.

Submission checklist:

- [ ] GitHub repository with this project.
- [ ] Fadi-97 added as a collaborator again on submission day.
- [ ] Incremental commits, not one final commit.
- [ ] `docker-compose.yml`, `README.md`, `config-repo/` and every service folder in the repository root.
- [ ] Report exported to PDF and placed in `report/`.
- [ ] Repository link and fresh invitation e-mailed before 4 December.
- [ ] Presentation rehearsed for 9 December, 15 minutes.
