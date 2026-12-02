# ShopStream verification runbook

This file is the short, command-oriented companion to the design report. Run it after
`docker compose up -d --build` has reported all services as healthy.

## 1. Start and inspect

```powershell
docker compose up -d --build
docker compose ps
```

Expected: `api-gateway` is the only service with a published port (`0.0.0.0:8080->8080`).
All application services report `healthy` except `product-service-2`, which is the second
instance of the same image and is simply `Up`; MySQL, Kafka, Redis and Elasticsearch are
internal only.

```powershell
docker compose config
```

Expected: only `api-gateway` has a `ports:` entry.

## 2. Run the smoke test

```powershell
./scripts/smoke-test.ps1
```

The script creates a product, places a normal order, waits for `CONFIRMED`, checks the
stock decrease, places an oversized order and waits for `REJECTED`, searches the new
product, checks a cart checkout clears the cart, and checks a rejected checkout returns
`409` while keeping the cart.

Expected final line: `SMOKE TEST PASSED`.

## 3. Kafka topics

```powershell
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh `
  --bootstrap-server localhost:9092 --describe
```

Expected: `order-events`, `inventory-events` and `product-events`, each with 3 partitions
and replication factor 1.

## 4. Eureka

```powershell
docker compose exec discovery-server wget -qO- http://localhost:8761/eureka/apps/PRODUCT-SERVICE
docker compose exec discovery-server wget -qO- http://localhost:8761/eureka/apps/ORDER-SERVICE
```

Expected: two `PRODUCT-SERVICE` instances with status `UP`, and one `ORDER-SERVICE`
instance.

## 5. Elasticsearch

```powershell
docker compose exec elasticsearch curl -s "http://localhost:9200/products/_mapping?pretty"
docker compose exec elasticsearch curl -s "http://localhost:9200/_cluster/health?pretty"
```

Expected: `name`/`description` = `text`, `category` = `keyword`, `price` = `double`,
`stock` = `integer`; cluster status `green`.

## 6. Redis

```powershell
docker compose exec redis redis-cli -a shopstream-redis TTL carts:smoke-bad
docker compose exec redis redis-cli -a shopstream-redis KEYS "products::*"
```

Expected: the cart TTL is close to `86400` seconds; a product cache key appears after
reading a product and disappears after an update or stock reservation.

## 7. Notification e-mails

```powershell
docker compose logs --tail=200 notification-service
```

Expected lines containing `email: order ... was confirmed` and
`email: order ... was rejected`.

## 8. Screenshots for the report

Capture these from the running Compose environment (see Appendix D of the report):

1. `docker compose ps` with healthy services.
2. Eureka showing two `PRODUCT-SERVICE` instances.
3. Postman create-product 201 response.
4. Postman order response changing from `PENDING` to `CONFIRMED`.
5. Product read before/after the order, showing stock `10 -> 8`.
6. Oversized order `REJECTED` response with unchanged stock.
7. Kafka `--describe` output showing 3 partitions.
8. Elasticsearch `_mapping` and a search response.
9. Redis `TTL carts:smoke-bad` and the product cache key.
10. notification-service log with the e-mail lines.
11. Gateway response headers containing `X-Request-Id` and the matching gateway log.

## 9. Reset

```powershell
docker compose down
docker compose up -d --build
```

Use `docker compose down -v` only when you intentionally want to delete MySQL, Redis and
Elasticsearch data.
