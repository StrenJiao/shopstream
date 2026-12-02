# Verification evidence

These files were produced from the running Docker Compose stack on 2 December 2026.
They are not mock data: `compose-ps.txt`, the Kafka/Eureka/Elasticsearch/Redis outputs and
the logs were captured with the commands shown below.

| File | What it shows |
|---|---|
| `compose-ps.txt` | all containers, health status and the single published port |
| `smoke-test.txt` | full `scripts/smoke-test.ps1` output, ending in `SMOKE TEST PASSED` |
| `eureka-dashboard.png` | real Eureka dashboard with all services and two product instances |
| `eureka-product-service.json` | Eureka registry data for the two product instances |
| `kafka-topics.txt` | the three project topics, 3 partitions each |
| `es-mapping.json` | explicit `products` mapping |
| `es-health.json` | `green` single-node cluster |
| `redis-ttl.txt` | remaining TTL of the rejected cart |
| `notification.log` | notification-service e-mail lines |
| `idempotency.log` | replay of an already-processed order and the unchanged stock |
| `gateway-products.txt` | gateway response including `X-Request-Id` |
| `api-products.png`, `api-order-confirmed.png`, `api-search.png` | raw API responses rendered by Edge |

## Reproduce

```powershell
docker compose ps
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server localhost:9092 --describe
docker compose exec discovery-server wget -qO- --header="Accept: application/json" http://localhost:8761/eureka/apps/PRODUCT-SERVICE
docker compose exec elasticsearch curl -s "http://localhost:9200/products/_mapping?pretty"
docker compose exec elasticsearch curl -s "http://localhost:9200/_cluster/health?pretty"
docker compose exec redis redis-cli -a shopstream-redis TTL carts:smoke-bad
docker compose logs --tail=300 notification-service
curl.exe -i http://localhost:8080/api/products
./scripts/smoke-test.ps1
```

The Eureka dashboard is not published to the host by design (only the gateway is). For a
dashboard screenshot, temporarily forward it and delete the proxy afterwards:

```powershell
docker run -d --rm --name eureka-proxy --network shopstream_shopstream -p 8761:8761 `
  alpine/socat tcp-listen:8761,fork,reuseaddr tcp:discovery-server:8761
# open http://localhost:8761 and take the screenshot
docker stop eureka-proxy
```

## Report usage

`eureka-dashboard.png` can be inserted directly into the report as the Eureka screenshot.
The text outputs can be shown as terminal screenshots; for the Postman requirement, import
`docs/ShopStream.postman_collection.json` and capture the create-order, confirmed-order,
search and cart requests from Postman.
