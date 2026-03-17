## Reservation Service

The Reservation Service handles the most critical business workflow in the system.

**Responsibilities**
- Create reservations
- Maintain reservation lifecycle state
- Track reservation history
- Coordinate payment-related workflows
- Publish inventory-impacting events for read-model projection

**Why it is critical**
- Reservation creation is the main consistency-sensitive workflow
- Inventory must not be oversold
- Payment and reservation coordination must be handled carefully

**Primary data dependency**
- **DynamoDB** as source of truth
- **Stripe** for payment integration
- **Amazon SQS** for projection events

---

## DynamoDB Mapping
The tables below are following a Single Table Design and is common table for storing user-related information for many microservices in the [**Hotel CRS**](../../README.md).


---

## Room Inventory

The inventory records represent the per-day availability of a specific room type in a given hotel.  
They are the core write-side structure used to validate reservation requests and to derive the read model.


- **PK:** `HOTEL#{id}#ROOM#{type}`
- **SK:** `DATE#{yyyy-mm-dd}`

### Attributes
- `total_inventory`: total number of rooms of this type
- `available_inventory`: remaining sellable inventory for that night
- `final_daily_price`: effective price for the given night

Samples:

| PK                      | SK              | TotalInventory | AvailableInventory | FinalDailyPrice | 
|-------------------------|-----------------|----------------|--------------------|-----------------|
| HOTEL#123#ROOM#deluxe   | DATE#2026-06-06 | 20             | 5                  | 200000          |
| Hotel#444#ROOM#standard | DATE#2026-07-07 | 100            | 42                 | 70000           |

### Why this shape?
This layout allows the system to fetch a room type’s daily inventory over a date range using a single partition and ordered sort keys, which fits the reservation access pattern well.

---

## Reservation Idempotency

Idempotency records protect the create-reservation workflow from duplicate submissions caused by client retries, network failures, or repeated payment attempts.
They allow the service to safely detect whether a logically identical request is already in progress or has already completed.


- **PK:** `IDEMPOTENCY#{key}` where `key` is a deterministic string derived from:
  `guest_id + hotel_id + room_type + check_in + check_out`
- **SK:** `CREATE_RESERVATION`

### Attributes
- `reservation_id`: the reservation associated with this request, once created
- `status`: idempotency processing state, for example `IN_PROGRESS` or `COMPLETED`
- `created_at`: record creation timestamp
- `ttl`: expiration timestamp used for automatic cleanup

Samples:

| PK                                                     | SK                   | reservation_id | status        | created_at             | ttl          |
|--------------------------------------------------------|----------------------|----------------|---------------|------------------------|--------------|
| `IDEMPOTENCY#77777#123#DELUXE#2026-06-10#2026-06-15`   | `CREATE_RESERVATION` | `RES-123`      | `IN_PROGRESS` | `2026-03-16T10:15:00Z` | `1770000000` |
| `IDEMPOTENCY#88888#444#STANDARD#2026-07-01#2026-07-03` | `CREATE_RESERVATION` | `RES-456`      | `COMPLETED`   | `2026-03-16T10:20:00Z` | `1770003600` |

### Why this shape?
Using a deterministic idempotency key ensures that retries for the same logical reservation request resolve to the same DynamoDB item. This allows the service to short-circuit duplicate execution, 
return an existing result when appropriate, and keep the reservation workflow safe under at-least-once client behavior.

---

## Reservation

Reservation records store the reservation aggregate itself.
They capture the guest, stay period, selected room type, payment coordination fields, and internal flags needed to manage the reservation lifecycle reliably.


- **PK:** `RESERVATION#{id}`
- **SK:** `METADATA`

### Attributes
- `reservation_id`: unique reservation identifier
- `guest_id`: guest who created the reservation
- `hotel_id`: hotel being booked
- `room_type`: reserved room type
- `check_in_date`: start date of the stay
- `check_out_date`: end date of the stay
- `status`: current reservation status, for example PENDING_PAYMENT, CONFIRMED, CANCELLED, or EXPIRED
- `total_price`: total computed price for the full stay
- `payment_intent`: Stripe payment intent identifier
- `payment_expiration`: deadline for completing payment
- `idempotency_key`: reference to the request idempotency key used during creation
- `inventory_released`: boolean flag indicating whether reserved inventory has already been restored after cancellation or expiration


Samples:

| PK                | SK         | guest_id  | hotel_id    | room_type  | check_in_date | check_out_date | status            | total_price |
|-------------------|------------|-----------|-------------|------------|---------------|----------------|-------------------|------------:|
| `RESERVATION#123` | `METADATA` | `GUEST#1` | `HOTEL#123` | `DELUXE`   | `2026-06-10`  | `2026-06-15`   | `PENDING_PAYMENT` |     1000000 |
| `RESERVATION#444` | `METADATA` | `GUEST#2` | `HOTEL#444` | `STANDARD` | `2026-07-01`  | `2026-07-03`   | `CONFIRMED`       |      140000 |

### Why this shape?
The reservation aggregate is modeled as a dedicated item keyed by reservation ID because the dominant access pattern is direct lookup and lifecycle updates by reservation identifier.
This keeps the write path simple, makes status transitions explicit, and provides a stable anchor for payment reconciliation, cancellation handling, and downstream event publication.

