# Event schemas

All events are JSON objects published to Kafka. `event_id` is an idempotency key,
`aggregate_key` is the Kafka partition key, and `occurred_at` is an ISO-8601 UTC
timestamp.

## inventory.events

### InventoryReserved

```json
{
  "event_id": "uuid",
  "event_type": "InventoryReserved",
  "aggregate_key": "store-id:product-id",
  "occurred_at": "2026-12-21T18:00:00Z",
  "reservation_id": "uuid",
  "store_id": "store-id",
  "product_id": "product-id",
  "qty": 1,
  "available_stock": 99
}
```

### InventoryConfirmed

Same envelope as `InventoryReserved`; `available_stock` is unchanged and the
reservation is marked confirmed.

### InventoryReleased

Same envelope as `InventoryReserved`; `available_stock` is restored.

### InventorySeeded

```json
{
  "event_id": "uuid",
  "event_type": "InventorySeeded",
  "aggregate_key": "store-id:product-id",
  "occurred_at": "2026-12-21T18:00:00Z",
  "store_id": "store-id",
  "product_id": "product-id",
  "available_stock": 100
}
```

## order.events

### CheckoutStarted

```json
{
  "event_id": "uuid",
  "event_type": "CheckoutStarted",
  "aggregate_key": "order-id",
  "occurred_at": "2026-12-21T18:00:00Z",
  "order_id": "order-id",
  "reservation_id": "reservation-id",
  "status": "PAYMENT_PENDING"
}
```

### OrderConfirmed

Same envelope as `CheckoutStarted`, with `status: "CONFIRMED"`.

### OrderFailed

Same envelope as `CheckoutStarted`, with `status: "FAILED"`.

The notification worker uses `event_id` for durable Redis-backed deduplication.
Consumers must ignore duplicate event IDs and preserve aggregate-key ordering.
