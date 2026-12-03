# 15-minute demo runbook

Demo date: Wednesday, 9 December 2026.  
Project root: `D:\ShopStream`.

## Before the demo (start 15 minutes early)

```powershell
cd D:\ShopStream
docker compose up -d
docker compose ps
```

Expected: the gateway is the only container with a host port (`8080`); all application
services are `healthy` except `product-service-2`, which is the second instance and can be
simply `Up`.

Open Postman and make sure the `ShopStream` collection is imported and `baseUrl` is
`http://localhost:8080`.

Optional, for the Eureka dashboard on the projector:

```powershell
docker run -d --rm --name eureka-proxy --network shopstream_shopstream -p 8761:8761 alpine/socat tcp-listen:8761,fork,reuseaddr tcp:discovery-server:8761
```

Open `http://localhost:8761`, then remove the proxy after the demo:

```powershell
docker stop eureka-proxy
```

Keep these fallback images open in a second window in case Docker or the network fails:

- `D:\ShopStream\report\screenshots\eureka.png`
- `D:\ShopStream\report\screenshots\compose-kafka.png`
- `D:\ShopStream\report\screenshots\es-redis.png`
- `D:\ShopStream\report\screenshots\notifications-gateway.png`
- `D:\ShopStream\report\screenshots\postman-order-confirmed.png`

Do **not** run `docker compose down -v` before the demo; that deletes the databases, Redis
and Elasticsearch data.

## Timeline

| Time | What to show | What to say |
|---:|---|---|
| 0:00-1:30 | Architecture figure from the report | Five business services, Kafka/Elasticsearch/Redis, one MySQL per data owner, gateway as the only public port |
| 1:30-3:00 | `docker compose ps`, gateway only on 8080 | One command starts the whole system; everything else is internal |
| 3:00-4:30 | Create a product in Postman, `GET /api/products/{id}` | Product CRUD, JPA entity, Redis cache |
| 4:30-7:00 | Create an order, show `PENDING`, wait, `GET` order | Kafka event flow, stock reservation, `CONFIRMED` |
| 7:00-8:00 | Product `GET` before/after | Stock decreased atomically; cache was evicted |
| 8:00-9:30 | Oversized order, `REJECTED` | All-or-nothing reservation; `processed_orders` ledger |
| 9:30-10:30 | `docker compose logs --tail=40 notification-service` | Final `email:` lines for confirmed/rejected |
| 10:30-12:00 | Search by text/category/price | Elasticsearch mapping and query; index fed by `product-events` |
| 12:00-13:30 | Cart TTL, add item, checkout | Redis 24-hour TTL; cart cleared only after `CONFIRMED` |
| 13:30-14:30 | Eureka and gateway header | Two `PRODUCT-SERVICE` instances; Feign load balancing; `X-Request-Id` |
| 14:30-15:00 | One lesson learned | Duplicate events, cache coherence, startup ordering, or the async checkout decision |

## Exact commands

### 1. Containers and topology

```powershell
docker compose ps
docker compose config
```

Point out that only `api-gateway` has a published port.

### 2. Product

In Postman:

```text
Products → Create keyboard → Send
```

Expected: `201 Created`, body contains `"id"` and `"stock": 10`.

```powershell
curl.exe -i http://localhost:8080/api/products
curl.exe http://localhost:8080/api/products/1
```

Show `X-Request-Id` in the response headers.

### 3. Order and Kafka

In Postman:

```text
Orders → Create order → Send
```

Expected: `201 Created`, `"status": "PENDING"`. The collection automatically saves the new
`orderId`.

Wait 2-3 seconds, then:

```text
Orders → Get order (uses saved orderId) → Send
```

Expected: `200 OK`, `"status": "CONFIRMED"`.

Show the logs:

```powershell
docker compose logs --tail=30 order-service
docker compose logs --tail=30 product-service
```

Look for `Published PLACED`, `Reserved stock`, `Published STOCK_RESERVED`, and
`Published CONFIRMED`.

### 4. Rejection

In Postman:

```text
Orders → Create oversized order (rejection demo) → Send
```

Wait 2-3 seconds and call `List orders`, or open `GET /api/orders/{id}`. Expected:
`"status": "REJECTED"` with a reason such as `Not enough stock for product ...`.

Show stock unchanged:

```powershell
curl.exe http://localhost:8080/api/products/1
```

### 5. Search

```powershell
curl.exe "http://localhost:8080/api/search?q=keyboard"
curl.exe "http://localhost:8080/api/search?category=peripherals&minPrice=50&maxPrice=100"
```

Or use the Postman `Search` folder.

### 6. Cart and Redis

In Postman, use `Cart` or:

```powershell
curl.exe -X POST http://localhost:8080/api/carts/demo/items -H "Content-Type: application/json" -d "{\"productId\":1,\"quantity\":1}"
docker compose exec redis redis-cli -a shopstream-redis TTL carts:demo
curl.exe http://localhost:8080/api/carts/demo
curl.exe -X POST http://localhost:8080/api/carts/demo/checkout
curl.exe http://localhost:8080/api/carts/demo
```

Expected: TTL close to 86400; after a confirmed checkout the cart is empty.

### 7. Eureka and request id

Open `http://localhost:8761` if the proxy is running, or show the prepared Eureka screenshot.
Point out `PRODUCT-SERVICE` with two instances.

```powershell
docker compose logs --tail=20 api-gateway
```

The log line contains `requestId=...`; the `curl -i` response contains the same
`X-Request-Id`.

### 8. Kafka topic check

```powershell
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --describe
```

Expected: `order-events`, `inventory-events` and `product-events`, three partitions each.

## If something fails

- If the gateway is not up yet, wait 30-60 seconds and re-run `docker compose ps`.
- If Postman cannot connect, check `http://localhost:8080/actuator/health`.
- If the order stays `PENDING`, check `docker compose logs product-service`; the consumer may
  still be rebalancing.
- If the demo machine restarts, run `docker compose up -d` and wait for healthy containers.
- Fall back to the screenshots in `report/screenshots/`; do not spend the demo debugging.

## Likely questions

**Why Kafka instead of a synchronous stock call?**
The HTTP request returns quickly; product-service owns stock and answers asynchronously. It
also decouples retries and allows more consumers later.

**What if Kafka delivers the same event twice?**
`processed_orders` is written in the same transaction as the stock decrement. A replay finds
the existing row and returns the previous outcome without touching stock.

**Why is the cart not deleted immediately?**
A `201 PENDING` order is not yet accepted. The cart service polls briefly and deletes the cart
only after `CONFIRMED`; on `REJECTED` or `PENDING` it keeps the cart.

**Why one MySQL per service?**
Each service owns its data. No service reads another service's database; the search index is a
derived read model rebuilt from events.

**Why is only the gateway published?**
Clients should not bypass routing, load balancing and the request-id filter. All other ports
are internal to the Compose network.

**What would you improve?**
A transactional outbox for reliable event publication, distributed tracing, and failure
injection tests for Kafka/MySQL/Redis outages.
