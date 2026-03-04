# Hotel Reservation System v0.1

## Overview

This project is a **v0.1** implementation of a Hotel Reservation System built to validate the core booking and inventory invariants before moving to a full production-grade CQRS design.

The system uses:

* **DynamoDB** as the **write source of truth** (inventory + reservations)
* **MySQL** as the **read/search model** (precomputed availability by room type and day)
* **SQS FIFO** as a lightweight async projection queue
* **Spring Boot** for API, command orchestration, and background jobs

The goal of v0.1 is not feature completeness. The goal is to build a compact system that is:

* correct under concurrency
* explicit about eventual consistency
* easy to reason about and evolve

---

## Why v0.1 Exists

The full target architecture (CQRS + CDC + reconciliation + payment webhooks + scaling concerns) is the right long-term direction, but implementing all of it at once adds too much complexity too early.

v0.1 is the stepping stone.

It proves the hardest parts first:

1. **No overbooking** under concurrent requests
2. **Multi-night booking** with atomic inventory decrements
3. **Hold expiration** returns inventory correctly
4. **Cancellation** returns inventory exactly once (idempotent)
5. **Fast search** from a read-optimized MySQL projection
6. **Eventual consistency** between write and read paths
7. **Recovery path** (reconciliation) when projection drifts

---

## v0.1 Scope

### Included

#### Core domain

* Hotels
* Room types (inventory managed by room type, not physical room number)
* Daily inventory records per room type
* Reservations (multi-night)
* Reservation hold / payment timeout
* Basic cancellation flow

#### APIs

* Search availability by **hotel + date range**
* Create reservation hold
* Confirm payment (mock)
* Cancel reservation
* Get reservation status

#### Infrastructure

* Spring Boot API service
* DynamoDB write model
* MySQL read model
* SQS FIFO queue for projection updates
* Spring projector worker (consumer)
* Scheduled hold expiration sweeper
* Scheduled/manual reconciliation job

### Explicitly Out of Scope (for v0.1)

These are intentionally deferred:

* Amenities filters
* Stripe integration (real webhooks)
* Full observability stack (Grafana/Prometheus/OpenTelemetry)
* Promotions / coupons / rate plans
* Redis caching
* OpenSearch / Elasticsearch
* Region/city-wide search
* Physical room assignment
* Search ranking and personalization
* Channel manager integration
* Multi-currency / tax complexity

---

## High-Level Design

This is a **hybrid CQRS** design.

### Write path (authoritative)

DynamoDB stores the source of truth for:

* inventory by day (per hotel + room type)
* reservations and their lifecycle state

All booking and un-booking operations happen here using **atomic transactions**.

### Read path (optimized for search)

MySQL stores a precomputed table of available room nights, used for fast search queries.

This allows the search API to avoid expensive transactional reads from DynamoDB and provides a simple SQL-based query path for room-type availability checks.

### Async projection

Projection events are produced after successful writes and sent to **SQS FIFO**.
A projector worker consumes those events and updates the MySQL read model.

This means the read model is **eventually consistent** by design.

---

## Why SQS FIFO Instead of DynamoDB Streams (in v0.1)

For v0.1, DynamoDB Streams + Lambda is a valid choice, but it adds setup and operational complexity too early.

We use **SQS FIFO** because it gives us:

* simple queue semantics
* easier local development and debugging
* ordered processing per message group
* retry handling and backpressure control
* a smooth migration path to Streams later

### Important caveat

SQS is **not** CDC by itself.

To avoid the dual-write gap (DynamoDB write succeeds but event publish fails), v0.1 uses a **Transactional Outbox** pattern in DynamoDB.

---

## Core Patterns Used

### 1) Room-Type Inventory Modeling

Inventory is tracked at the **room type** level, not per physical room number.

Example:

* Hotel A
* Room Type: Deluxe Double
* Date: 2026-03-10
* `total_inventory = 12`
* `available_inventory = 7`

This keeps booking logic compact and scales better for search and pricing than per-room tracking.

---

### 2) Atomic Multi-Night Booking with DynamoDB Transactions

A reservation hold is created by decrementing availability for each requested night in one `TransactWriteItems` call.

For each night:

* `available_inventory = available_inventory - 1`
* only if `available_inventory > 0`

If any night fails the condition, the whole transaction fails.

This guarantees:

* no partial bookings
* no double-booking
* no overbooking due to race conditions

---

### 3) Transactional Outbox (reliable async projection)

Every successful command transaction writes an **Outbox event item** in DynamoDB as part of the same transaction.

This guarantees:

* if inventory/reservation changes are committed, the projection event exists
* if the command fails, no projection event is emitted

A scheduled publisher job reads pending outbox events and publishes them to SQS FIFO.

---

### 4) Idempotent Projector

The MySQL projector consumer must be idempotent.

Even with SQS FIFO, duplicates can happen (retries, visibility timeout, publisher re-send).

To make projection safe, the projector writes to a MySQL ledger table:

* `projection_applied_events(event_id PK, applied_at)`

If `event_id` is already present, the event is skipped.

---

### 5) Eventual Consistency (and “Phantom Availability”)

Search reads MySQL, while booking writes DynamoDB.

This creates a natural window where a room may appear available in search but fail at booking because another user just reserved it.

This is expected and acceptable.

The API/UX contract is:

* Search = **snapshot** / best-effort availability
* Hold creation = **authoritative revalidation**

---

### 6) Reconciliation (healing drift)

Projection pipelines fail in real life.

v0.1 includes a reconciliation path to rebuild MySQL rows from DynamoDB for a hotel and date range.

This is used for:

* recovery after projector outages
* fixing drift caused by bugs or operator mistakes
* confidence during early development

---

## v0.1 Data Model

## Write Model (DynamoDB)

### Table: `roomtype_day_inventory`

**Partition Key (PK):** `hotel_id#type`
**Sort Key (SK):** `date` (`YYYY-MM-DD`)

Attributes:

* `hotel_id`
* `room_type`
* `date`
* `total_inventory`
* `available_inventory`
* `base_price`
* `updated_at`

---

### Table: `reservations`

**Partition Key (PK):** `reservation_id`
**Sort Key (SK):** `METADATA` 

Attributes:

* `reservation_id`
* `hotel_id`
* `room_type`
* `check_in_date`
* `check_out_date`
* `guest_email`
* `status` (`PENDING_PAYMENT`, `CONFIRMED`, `EXPIRED`, `CANCELLED`)
* `total_price`
* `payment_intent` (mock in v0.1)
* `expires_at` (epoch)
* `inventory_released` (boolean)
* `idempotency_key`
* `created_at`
* `updated_at`

Recommended GSIs:

* **Guest Reservations** `GSI1PK = guest_email` | `GSI1SK = reservation_id`
* **Hotel Reservations** `GSI1PK = hotel_id` | `GSI1SK = reservation_id`
* **Idempotency Check** `GSI1PK = idemportency_key` | `GSI1SK = METADATA`
* **Expiry Sweeper** `GSI1PK = status` | `GSI1SK = expires_at`

---

### Table: `reservation_idempotency`

**Partition Key (PK):** `IDEMPOTENCY#key`
**Sort Key (SK):** `CREATE_RESERVATION`

Attributes:

* `reservation_id`
* `created_at`
* `ttl`

---

### Table: `reservation_outbox`

**Partition Key (PK):** `event_id`

Attributes:

* `event_id`
* `aggregate_type` (`RESERVATION`, `INVENTORY`)
* `aggregate_id`
* `event_type` (`INVENTORY_DECREMENTED`, `INVENTORY_INCREMENTED`, ...)
* `payload` (compact JSON)
* `status` (`PENDING`, `SENT`, `FAILED`)
* `created_at`
* `sent_at`
* `retry_count`

> Note: This can also be implemented inside the same DynamoDB table (single-table design). In v0.1, a dedicated outbox table keeps the implementation easier to understand.

---

## Read Model (MySQL)

### Table: `room_type_available_nights`

Columns:

* `hotel_id` CHAR(36) NOT NULL
* `room_type` VARCHAR(15) NOT NULL
* `available_date` DATE NOT NULL
* `available_count` INT NOT NULL
* `price` INT NOT NULL
* `updated_at` DATETIME NOT NULL

Constraints:

* `PRIMARY KEY (hotel_id, room_type, available_date)`

Indexes (v0.1):

* `INDEX idx_hotel_date (hotel_id, available_date, room_type, available_count, price)`

This is enough for hotel-scoped searches in v0.1.

---

### Table: `projection_applied_events`

Columns:

* `event_id` VARCHAR(...) PRIMARY KEY
* `applied_at` DATETIME NOT NULL

Used by the projector to guarantee idempotent event application.

---

## API Design (v0.1)

## 1) Search Availability

`GET /hotels/{hotelId}/availability?checkin=YYYY-MM-DD&checkout=YYYY-MM-DD`

### Behavior

* Reads from MySQL (`room_type_available_nights`)
* Returns room types with contiguous availability for the full date range
* Marks results as snapshot-based (eventually consistent)

### Search logic (hole-in-dates safe)

A room type is returned only if:

* every date in `[checkin, checkout)` exists
* every date has `available_count > 0`

This is enforced with `GROUP BY room_type` + `HAVING COUNT(*) = nights`.

---

## 2) Create Hold

`POST /reservations`

Creates a reservation with **PENDING_PAYMENT** status and decrements inventory in DynamoDB atomically.

### Guarantees

* no overbooking
* no partial multi-night hold
* idempotent via `idempotency_key`

Returns:

* `reservation_id`
* `status = PENDING_PAYMENT`
* `expires_at`
* mock `payment_intent`

---

## 3) Confirm Payment (Mock)

`POST /webhook/payments`

Updates reservation state to `CONFIRMED`.

### Notes

* Inventory is already reduced at hold time
* If reservation already confirmed, operation is idempotent
* If hold is expired, confirmation is rejected

---

## 4) Cancel Reservation

`POST /reservations/{id}/cancel`

Returns inventory to DynamoDB and updates state.

### Guarantees

* inventory returned exactly once
* repeated cancel requests are safe (idempotent)

---

## 5) Get Reservation

`GET /reservations/{id}`

Returns reservation details and current status.
### If user role is:
* GUEST -> return his own, 
* ADMIN or RECEPTIONIST -> return all reservations from their hotel

---

## Booking Lifecycle (v0.1)

### Reservation states

* `PENDING_PAYMENT`
* `CONFIRMED`
* `EXPIRED`
* `CANCELLED`

### State transitions

* `Create Reservation` → `PENDING_PAYMENT`
* `Confirm Payment` → `CONFIRMED`
* `Expiry Sweeper` → `EXPIRED`
* `Cancel` → `CANCELLED`

### Key invariant

Inventory release must happen **exactly once**.

This is enforced using:

* `inventory_released` flag
* conditional transaction checks in DynamoDB

---

## Async Projection Design (SQS FIFO)

## Event flow

1. Command succeeds in DynamoDB (`hold`, `cancel`, `expire`)
2. Outbox event is stored transactionally
3. Outbox publisher job reads pending events
4. Event is sent to SQS FIFO
5. Projector worker consumes event
6. MySQL read model is updated
7. Event marked applied in MySQL ledger
8. Outbox event marked `SENT`

---

## SQS FIFO conventions

### `MessageGroupId`

Use a stable group key to preserve ordering for related rows.

Suggested value:

* `hotelId#roomTypeId`

### `MessageDeduplicationId`

Use `event_id`.

This helps suppress duplicate sends within SQS’s deduplication window, but **consumer idempotency is still required**.

---

## Background Jobs (v0.1)

## 1) Hold Expiry Sweeper

Runs every ~60 seconds.

Responsibilities:

* find reservations in `PENDING_PAYMENT` with `expires_at < now`
* mark them `EXPIRED`
* increment inventory back for all nights (exactly once)
* emit outbox events

---

## 2) Outbox Publisher

Runs continuously or on a short schedule.

Responsibilities:

* read `PENDING` outbox events
* publish to SQS FIFO
* mark outbox events as `SENT`
* retry failures with backoff

---

## 3) Reconciliation Job

Manual trigger first (scheduled later).

Responsibilities:

* rebuild MySQL availability rows from DynamoDB for a hotel + date range
* detect and heal projection drift
* provide operational recovery path

---

## Search Query Design (v0.1)

Search is hotel-scoped and date-range-based.

The MySQL read model stores one row per `(hotel_id, room_type, date)`.

### Example query shape

* Filter rows by hotel and date range
* Keep only rows with `available_count > 0`
* Group by room type
* Require row count to equal number of nights requested

This ensures there are **no holes in the date range**.

---

## Known Tradeoffs in v0.1

These are intentional and accepted for the first version.

### 1) Eventual consistency window

Search may briefly show stale availability.

Mitigation:

* booking hold endpoint is authoritative
* clear API semantics (`snapshot` availability)

### 2) No real payment provider yet

Payment confirmation is mocked.

Mitigation:

* reservation lifecycle and timeout behavior are still fully testable
* Stripe can be added later without changing inventory invariants

### 3) Limited search scope

Search is hotel-scoped, not city/region-wide.

Mitigation:

* validates the CQRS split first
* broader discovery can be added after the core is stable

---

## Testing Strategy (what v0.1 must prove)

### Concurrency

* two concurrent holds for the last room → only one succeeds
* high concurrency on low inventory never overbooks

### Correctness

* multi-night hold decrements all nights or none
* cancellation returns inventory exactly once
* expiry returns inventory exactly once

### Search integrity

* hole in dates excludes room type
* room type appears only when all nights are available

### Event pipeline

* projector duplicate event does not double-apply
* reconciliation heals a drifted row

---

## Project Structure (planned)

```text
src/main/java/com/hotel/crs
  api/
    AvailabilityController
    ReservationController
    dto/
  application/
    AvailabilityQueryService
    ReservationCommandService
    PaymentServiceMock
    ExpirySweeperJob
    OutboxPublisherJob
    ReconciliationService
  domain/
    ReservationStatus
    exceptions/
  infra/
    dynamodb/
      InventoryRepository
      ReservationRepository
      OutboxRepository
      IdempotencyRepository
      DynamoTransactionExecutor
    mysql/
      AvailabilityProjectionEntity
      AvailabilityProjectionRepository
      ProjectionAppliedEventRepository
    sqs/
      ProjectionEventProducer
      ProjectionEventConsumer
    projection/
      ProjectionUpdater
  config/
```

---

## Roadmap Beyond v0.1

## v0.2

* Replace mock payment with Stripe PaymentIntent flow
* Add webhook handling + webhook idempotency
* Improve outbox publisher retry strategy and metrics

## v0.3

* Move from hotel-only search to city/region search
* Add hotel metadata tables and additional indexes
* Add caching for hot searches (Redis)

## v0.4

* Add DynamoDB Streams/Lambda (or Kafka) if/when needed
* Compare operational tradeoffs vs current SQS outbox pipeline

## v1.x

* Physical room assignment layer
* Advanced pricing/rate plans
* Channel sync and external integrations
* Observability + SLOs + dashboards

---

## Design Principles for This Project

This project intentionally prioritizes:

1. **Correctness over feature count**
2. **Explicit tradeoffs over hidden complexity**
3. **Operational recovery over “happy path only” design**
4. **Incremental evolution** (v0.1 → v1.x)

If v0.1 is correct and testable, the later iterations become much easier to build with confidence.

---

## Status

This README describes the planned **v0.1 architecture and implementation scope**.

Next steps:

1. Create Flyway migrations for MySQL tables
2. Implement DynamoDB repositories + transaction command path
3. Implement hold/cancel/expire flows
4. Implement outbox publisher + SQS projector
5. Implement availability search query
6. Add integration and concurrency tests
