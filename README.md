# Blinkut Flash Sale (Java 25 / Spring Boot 3.5)

Includes all core, good-to-have, and bonus scaffolding:
- **M1**: 4 services + `common`, OpenAPI spec, `TokenAuthFilter` (`AUTH_ENABLED=true`).
- **M2**: Zero-oversell `PESSIMISTIC_WRITE`, 5-min TTL reservations, expiry reaper, `Semaphore` load shedding (`429` + `Retry-After`).
- **M3**: Idempotent checkout (`Idempotency-Key`), HMAC-SHA256 webhook verifier (`whsec_aiopen_r2_test`), confirm/release saga.
- **M4**: Transactional outbox + Kafka publisher, replay endpoint (`POST /api/internal/outbox/replay`), Redis-backed CQRS catalog read model.
- **M5**: Virtual waiting room (`POST /api/waiting-room/{productId}/join`).
- **M6**: `loadtest/k6-flash-sale.js`.
- **M7**: `CorrelationIdFilter`, Prometheus, Grafana dashboard JSON, and `ai-ops/copilot.py`.
- **G1/G2/Bonus**: `chaos/kill-consumer.sh`, DLQ topic (`order.events.dlq`), alternate-store lookup (`GET /api/inventory/alternates/{productId}`), Dockerfiles, and `k8s/inventory-deployment.yaml`.

## Run locally

```powershell
mvn clean package
docker compose up --build
```

The compose stack starts PostgreSQL, Redis, Kafka, Prometheus, Grafana, and all
four application services. Java 25 is the build/runtime target.

## Vercel deployment

Vercel can serve the static `public/index.html` page and proxy `/api/*` requests,
but it cannot run this Java 25/Docker/Kafka/PostgreSQL stack. The Vercel page
provides an interactive setup/reserve/checkout demo; deploy the Java services
separately (for example, with Docker Compose or a container platform),
then configure `INVENTORY_BACKEND_URL`, `CHECKOUT_BACKEND_URL`, and
`CATALOG_BACKEND_URL` in the Vercel project to their public service URLs.
`BACKEND_URL` remains supported as a fallback for the inventory service.

The catch-all function in `api/[...path].js` forwards the raw request body and
headers, including the signed payment webhook body and `x-signature`.

## Core API

- `POST /api/eval/setup` - seed stock and receive test bearer tokens.
- `GET /api/stores/{storeId}/products` - read catalog from Redis.
- `POST /api/cart/reserve` - atomic TTL reservation.
- `POST /api/checkout` with `Idempotency-Key` - create an order and start the
  mock payment saga.
- `POST /api/payments/webhook` with `x-signature` - apply a signed payment result.
- `GET /api/orders/{id}` - read order status.

The mock payment provider is delayed by `PAYMENT_DELAY_MS` (750 ms by default)
and fails at `PAYMENT_FAIL_RATE` (10% by default). The webhook secret defaults
to `whsec_aiopen_r2_test`.

## Validation

```powershell
mvn clean test
k6 run loadtest/k6-flash-sale.js
```

The k6 script reports requests per second, p95, error rate, and oversell count.
The oversell count is derived from successful reservations versus seeded stock.

## Event contracts

See [docs/event-schemas.md](docs/event-schemas.md). The OpenAPI contract is in
[docs/openapi.yaml](docs/openapi.yaml).
