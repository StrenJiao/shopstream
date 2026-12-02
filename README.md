# ShopStream

ShopStream is the semester project for **Development of Distributed Web Applications** at the University of Miskolc. It is a small e-commerce platform built from Spring Boot microservices, with one technology added at each step of the course: Docker, Kafka, Elasticsearch, Redis and Spring Cloud.

The whole system starts with one command:

```bash
docker compose up -d --build
```

The public API is then available only through the gateway at **http://localhost:8080**.

**Verified:** the complete Compose stack was started on 2 December 2026. All 14 containers started, 13 reported `healthy` and the second product-service instance was `Up`; `scripts/smoke-test.ps1` finished with `SMOKE TEST PASSED`. Raw command outputs are in [`docs/evidence/`](docs/evidence/).

---

## 1. Architecture

```mermaid
flowchart TB
    Client[Postman / browser] -->|:8080| GW[api-gateway]

    GW -->|lb://product-service| PS1[product-service #1]
    GW -->|lb://product-service| PS2[product-service #2]
    GW -->|lb://order-service| OS[order-service]
    GW -->|lb://cart-service| CS[cart-service]
    GW -->|lb://search-service| SS[search-service]

    PS1 --> PDB[(product-db<br/>MySQL 8.4)]
    PS2 --> PDB
    OS --> ODB[(order-db<br/>MySQL 8.4)]
    CS --> R[(redis:8)]
    PS1 --> R
    PS2 --> R
    SS --> ES[(elasticsearch:9.1)]

    PS1 <-->|order-events / inventory-events / product-events| K[(kafka:4.0 KRaft)]
    PS2 <-->|order-events / inventory-events / product-events| K
    OS <-->|order-events / inventory-events| K
    NS[notification-service] <-->|order-events / inventory-events| K
    SS <-->|product-events| K

    DS[discovery-server<br/>Eureka :8761] -.-> PS1
    DS -.-> PS2
    DS -.-> OS
    DS -.-> CS
    DS -.-> SS
    DS -.-> NS
    DS -.-> GW

    CFG[config-server<br/>:8888] -.->|central YAML| PS1
    CFG -.-> PS2
    CFG -.-> OS
    CFG -.-> CS
    CFG -.-> SS
    CFG -.-> NS
    CFG -.-> GW
```

### Services

| Service | Port (internal) | Responsibility | Data store |
|---|---|---|---|
| `api-gateway` | 8080 (published) | Single public entry point, routing, `X-Request-Id` | – |
| `product-service` | 8081 | Product CRUD, stock owner, Redis cache | `product-db` MySQL |
| `order-service` | 8082 | Orders, prices from product-service, order state machine | `order-db` MySQL |
| `search-service` | 8083 | Product search index fed by Kafka | Elasticsearch |
| `cart-service` | 8084 | Redis shopping carts and checkout | Redis |
| `notification-service` | 8085 | Logs the "e-mails" for final order states | – |
| `discovery-server` | 8761 | Eureka registry | – |
| `config-server` | 8888 | Central configuration from `config-repo/` | Git folder |
| `kafka` | 9092 | Event backbone, KRaft single node | – |
| `elasticsearch` | 9200 | Search index | `es-data` volume |
| `redis` | 6379 | Carts and product cache | `redis-data` volume |
| `product-db`, `order-db` | 3306 | One MySQL per owning service | named volumes |

Only `api-gateway:8080` is published to the host. All other ports stay on the internal Compose network. This is deliberate: clients must not be able to bypass the gateway.

### Data ownership

Each service owns its data and never reads another service's database:

- product data and stock live only in `product-db`;
- orders live only in `order-db`;
- carts and the product cache live only in Redis;
- the search index is a derived read model, rebuilt from `product-events`;
- services communicate through REST/Feign or Kafka events, never through shared tables.

---

## 2. Prerequisites

- Docker Desktop with **at least 6 GB** of memory (Elasticsearch + Kafka + MySQL + 8 JVMs).
- Docker Compose v2.
- Nothing else is required to run the system: Maven and JDK 21 run inside the Docker build.
- Optional for local development: JDK 21 and Maven 3.9+.

Check:

```bash
docker --version
docker compose version
```

---

## 3. Quick start

```bash
git clone <your-repository-url>
cd shopstream
docker compose up -d --build
```

The first build downloads Maven dependencies and Docker images, so it can take several minutes. Watch the startup:

```bash
docker compose ps
docker compose logs -f api-gateway
```

Wait until `api-gateway`, `product-service`, `order-service`, `cart-service` and `search-service` report healthy. Then:

```bash
curl http://localhost:8080/api/products
```

An empty list `[]` means the gateway, Eureka, config-server and product-service are working.

For a full automated API check (order confirmation, rejection, search, cart and checkout)
run `./scripts/smoke-test.ps1`; the command-by-command runbook is in
[`docs/VERIFICATION.md`](docs/VERIFICATION.md).

To stop:

```bash
docker compose down          # keeps the named volumes
docker compose down -v       # also deletes MySQL, Redis and Elasticsearch data
```

---

## 4. API walkthrough

All URLs go through the gateway. The gateway strips the `/api` prefix, so `/api/products` is forwarded to product-service as `/products`.

### 4.1 Products

Create two products:

```bash
curl -i -X POST http://localhost:8080/api/products \
  -H "Content-Type: application/json" \
  -d '{
    "name": "Mechanical Keyboard",
    "description": "Hot-swappable keyboard with brown switches",
    "category": "peripherals",
    "price": 89.90,
    "stock": 10
  }'

curl -i -X POST http://localhost:8080/api/products \
  -H "Content-Type: application/json" \
  -d '{
    "name": "27 inch Monitor",
    "description": "IPS monitor, 1440p, 165 Hz",
    "category": "displays",
    "price": 249.00,
    "stock": 5
  }'
```

Read, update and delete:

```bash
curl http://localhost:8080/api/products
curl http://localhost:8080/api/products/1
curl -X PUT http://localhost:8080/api/products/1 \
  -H "Content-Type: application/json" \
  -d '{"name":"Mechanical Keyboard","description":"Updated","category":"peripherals","price":79.90,"stock":10}'
curl -X DELETE http://localhost:8080/api/products/2
```

`GET /api/products/{id}` is cached in Redis under `products::{id}` for 10 minutes. Any product update, delete or stock reservation evicts the cache.

### 4.2 Orders (asynchronous)

```bash
curl -i -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -d '{"items":[{"productId":1,"quantity":2},{"productId":2,"quantity":1}]}'
```

The response is `201 Created` with status `PENDING`. Kafka then runs:

1. order-service publishes `OrderEvent(type=PLACED)` to `order-events`;
2. product-service reserves all lines in one transaction and publishes `InventoryEvent(type=STOCK_RESERVED)` or `STOCK_REJECTED`;
3. order-service consumes the inventory event and changes the order to `CONFIRMED` or `REJECTED`;
4. order-service publishes `OrderEvent(type=CONFIRMED/REJECTED)`;
5. notification-service logs the customer e-mail.

Poll the order:

```bash
curl http://localhost:8080/api/orders/1
```

Within a second or two the status becomes `CONFIRMED`. To see a rejection, order more than the available stock:

```bash
curl -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -d '{"items":[{"productId":2,"quantity":999}]}'
```

The order ends as `REJECTED` with a reason such as `Not enough stock for product 2`.

### 4.3 Search

```bash
curl "http://localhost:8080/api/search?q=keyboard"
curl "http://localhost:8080/api/search?category=peripherals"
curl "http://localhost:8080/api/search?minPrice=50&maxPrice=100&page=0&size=10"
curl "http://localhost:8080/api/search?q=monitor&category=displays&minPrice=100"
```

The mapping is explicit: `name` and `description` are `text`, `category` is `keyword`, `price` is `double`, `stock` is `integer`. The combined query is built with `ElasticsearchOperations` + `Criteria`; `GET /api/search/category/{category}` demonstrates a derived repository query.

### 4.4 Cart and checkout

```bash
# add two keyboards
curl -X POST http://localhost:8080/api/carts/alice/items \
  -H "Content-Type: application/json" \
  -d '{"productId":1,"quantity":2}'

# change the quantity
curl -X PUT http://localhost:8080/api/carts/alice/items/1 \
  -H "Content-Type: application/json" \
  -d '{"quantity":3}'

# read the cart
curl http://localhost:8080/api/carts/alice

# remove one line / empty the cart
curl -X DELETE http://localhost:8080/api/carts/alice/items/1
curl -X DELETE http://localhost:8080/api/carts/alice

# checkout
curl -i -X POST http://localhost:8080/api/carts/alice/checkout
```

Carts are stored as `@RedisHash("carts")` with a **24-hour TTL** (`Cart.DEFAULT_TTL_SECONDS = 86400`). Check it:

```bash
docker compose exec redis redis-cli -a shopstream-redis TTL carts:alice
```

Checkout semantics:

- `201 Created` – order reached `CONFIRMED`; the cart was deleted.
- `409 Conflict` – order reached `REJECTED`; the cart is kept so the customer can change it.
- `202 Accepted` – still `PENDING` after an 8-second wait; the cart is kept.
- `503 Service Unavailable` – order-service could not be called; the cart is kept.

The cart is therefore **never cleared before the order is accepted**.

---

## 5. Kafka design

### Topics

| Topic | Partitions | Key | Events | Producer | Consumers |
|---|---:|---|---|---|---|
| `order-events` | 3 | `orderId` | `PLACED`, `CONFIRMED`, `REJECTED` | order-service | product-service, notification-service |
| `inventory-events` | 3 | `orderId` | `STOCK_RESERVED`, `STOCK_REJECTED` | product-service | order-service, notification-service |
| `product-events` | 3 | `productId` | `CREATED`, `UPDATED`, `DELETED` | product-service | search-service |

The topics are declared with `NewTopic` / `TopicBuilder` in `common/.../KafkaTopicConfig.java`, three partitions and one replica. Because the key is the order id or product id, all events for one aggregate go to the same partition and stay ordered.

### JSON and type headers

`spring-kafka`'s `JsonSerializer` and `JsonDeserializer` are configured in `config-repo/application.yml`. Every event is a record from `common`; the type header points at the same fully qualified class in every service, so consumers can deserialize without a shared runtime dependency. The trusted package is restricted to `hu.unimiskolc.dwa.shopstream.common.events`.

Example `OrderEvent`:

```json
{
  "orderId": 1,
  "type": "PLACED",
  "items": [
    {"productId": 1, "quantity": 2, "unitPrice": 89.90}
  ],
  "totalAmount": 179.80,
  "reason": null,
  "occurredAt": "2026-12-02T21:00:00Z"
}
```

### Idempotent stock reservation

`StockReservationService.reserve` runs in one `@Transactional` method:

1. look up `processed_orders` by `orderId`; if present, return the previous outcome and do **not** touch stock;
2. lock every product row with `PESSIMISTIC_WRITE` (`findByIdForUpdate`);
3. check every line before changing anything;
4. decrement all lines;
5. insert a `processed_orders` row with the outcome in the same transaction.

A replayed `OrderPlaced` therefore cannot reduce stock twice. If one line is short, no line is decremented. The processed-order row is written even for a rejection, so a replay returns the same rejection.

### Order state machine

```
POST /orders
     |
     v
  PENDING --StockReserved--> CONFIRMED
     |
     +----StockRejected----> REJECTED
```

`applyInventory` ignores a second inventory event for an order that is no longer `PENDING`. This makes the order consumer idempotent as well.

---

## 6. Spring Cloud details

### Eureka

`discovery-server` runs with `@EnableEurekaServer` on port 8761. Every other application includes the Eureka client and registers under its `spring.application.name`. Compose starts **two** product-service containers (`product-service` and `product-service-2`) with the same application name; Eureka lists two `PRODUCT-SERVICE` instances.

Inspect the registry:

```bash
docker compose exec discovery-server \
  wget -qO- http://localhost:8761/eureka/apps
```

### Central configuration

`config-server` uses the `native` profile and serves the files in `config-repo/`:

- `application.yml` – shared Eureka, Kafka, Redis, cache and topic names;
- `product-service.yml`, `order-service.yml`, `search-service.yml`, `cart-service.yml`, `notification-service.yml`, `api-gateway.yml` – service-specific values.

Every client imports it with:

```yaml
spring:
  config:
    import: optional:configserver:${CONFIG_SERVER_URL:http://localhost:8888}
```

Database URLs, Kafka bootstrap servers, topic names, Redis host/password and Elasticsearch URI are in the config repository, not hard-coded in Java.

### Feign and load balancing

- order-service → product-service: `@FeignClient(name = "product-service", path = "/products")`
- cart-service → order-service: `@FeignClient(name = "order-service", path = "/orders")`

Neither client contains a host or port. Eureka supplies the instance list and Spring Cloud LoadBalancer performs round-robin. With two product-service instances, successive order creations call different instances.

### Gateway

Routes in `config-repo/api-gateway.yml`:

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

`RequestIdFilter` is a `GlobalFilter` with highest precedence. It:

1. reuses an incoming `X-Request-Id` or generates a UUID;
2. mutates the request so the header reaches the downstream service;
3. copies the id to the response;
4. logs `requestId=... METHOD PATH -> STATUS (ms)`.

Test it:

```bash
curl -i http://localhost:8080/api/products
# look for X-Request-Id in the response

docker compose logs api-gateway | Select-String "requestId"
```

---

## 7. Project layout

```
shopstream/
├── pom.xml                     Maven reactor (Boot 4.0.10, Cloud 2025.1.5, Java 21)
├── common/                     shared Kafka event records + topic declarations
├── product-service/            product CRUD, stock, cache
├── order-service/              orders, pricing, state machine
├── search-service/             Elasticsearch index and search API
├── cart-service/               Redis carts and checkout
├── notification-service/       e-mail log consumer
├── discovery-server/           Eureka
├── config-server/              Spring Cloud Config Server
├── api-gateway/                Spring Cloud Gateway + request-id filter
├── config-repo/                central YAML served by config-server
├── docker-compose.yml          one-command environment
├── report/                     written design report
└── README.md
```

Each service has its own `Dockerfile`. All images use a multi-stage build (`maven:3.9.9-eclipse-temurin-21` → `eclipse-temurin:21-jre-alpine`) and run as a non-root user.

---

## 8. Build and test locally (optional)

```bash
# JDK 21; the wrapper downloads Maven 3.9.9 on first use
./mvnw clean test
./mvnw clean package

# Windows
mvnw.cmd clean test
```

The tests cover the domain rules that are easy to get wrong:

- stock reservation is all-or-nothing and idempotent;
- an order can only move from `PENDING` to a final state once;
- cart quantity changes and the 24-hour TTL constant;
- product request validation.

Docker is the supported way to run the complete system because it supplies MySQL, Kafka, Redis and Elasticsearch.

---

## 9. Fifteen-minute demo script

1. **One command** – `docker compose up -d --build`, then `docker compose ps`. Point out that only 8080 is published.
2. **Gateway + discovery** – `curl -i localhost:8080/api/products`; show `X-Request-Id` and the gateway log. Show two `PRODUCT-SERVICE` instances in Eureka.
3. **Docker/MySQL** – create a product, show `product-db` and the named volume; restart product-service and show the product is still there.
4. **Kafka** – create an order; show `PENDING` → `CONFIRMED`; show product stock decreased. Create an oversized order and show `REJECTED`. Show `notification-service` e-mails in `docker compose logs`.
5. **Idempotency** – replay the same `OrderPlaced` event from a Kafka console producer or explain the `processed_orders` table; stock does not change twice.
6. **Elasticsearch** – search by text, category and price range; show the `products` index mapping.
7. **Redis** – create a cart, show `TTL carts:alice`, checkout with enough stock and show the cart is gone; checkout with too much stock and show 409 + cart kept.
8. **Spring Cloud** – show config-server values, Feign call chain (`gateway → order-service → product-service`), and the gateway route with `StripPrefix`.
9. **Report** – open `report/ShopStream-Design-Report.docx`, summarize design decisions and challenges.

---

## 10. Troubleshooting

| Symptom | Cause / fix |
|---|---|
| `api-gateway` unhealthy | Config-server or Eureka not healthy yet. `docker compose logs config-server discovery-server`. |
| `503` from gateway | No registered instance yet, or the service is down. Check `docker compose ps` and Eureka. |
| `Communications link failure` | MySQL not healthy, or wrong JDBC host. Inside a container the host is `product-db`, never `localhost`. |
| Kafka consumer keeps reconnecting | `KAFKA_ADVERTISED_LISTENERS` must be `PLAINTEXT://kafka:9092` for containers. |
| Search returns nothing | Give Kafka a second after product creation; check `search-service` logs for `Indexed product`. |
| Elasticsearch exits with 137 | Docker Desktop has too little memory. Raise it to 6 GB. |
| Port 8080 already in use | Stop the other process or change the gateway host port in `docker-compose.yml`. |
| Checkout returns 202 | Kafka is slow; the cart is intentionally kept. Retry after checking the order. |
| Full reset | `docker compose down -v`, then `docker compose up -d --build`. |

---

## 11. Submission checklist

- [ ] GitHub repository contains this project.
- [ ] `Fadi-97` is added as a collaborator **again on the submission day** (invitations expire after 7 days).
- [ ] Commit history is incremental, not one final commit.
- [ ] `docker-compose.yml` and `README.md` are in the repository root.
- [ ] The report is in `report/` and covers every step: classes, annotations, configuration, why, and screenshots.
- [ ] The repository link and a fresh collaborator invitation are sent to the lecturer before **4 December**.
- [ ] Presentation prepared for **9 December**, 15 minutes.

The detailed report is at [`report/ShopStream-Design-Report.docx`](report/ShopStream-Design-Report.docx). It contains the architecture diagram, per-step design decisions, code excerpts, a verification checklist and a screenshot plan. Replace the bracketed name, Neptun code and repository URL on the cover before submitting.

A ready-to-import Postman collection is in [`docs/ShopStream.postman_collection.json`](docs/ShopStream.postman_collection.json).
