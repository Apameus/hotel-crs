## Hotel Management Service

The Hotel Management Service owns the core hotel-domain write workflows.

It is responsible for reservation lifecycle initiation, room inventory configuration, room-type metadata management, and pricing updates. It acts as the primary write-side service for hotel operational data and publishes domain events that are later consumed asynchronously by downstream processors.

### Responsibilities
- Create and cancel reservations
- Maintain reservation lifecycle state on the write side
- Manage room types and room-related metadata
- Manage room pricing updates and date-specific price overrides
- Persist authoritative hotel-domain write state
- Publish domain events to **Amazon SQS FIFO** for downstream processing

### Primary dependencies
- **DynamoDB** for write-side state ownership
- **Amazon SQS FIFO** for asynchronous event publishing

---

## Role in the Architecture

The Hotel Management Service is the main write-side entry point for hotel operations.

It owns commands that modify reservation, inventory, room-management, and pricing state, but it does not directly maintain the MySQL read model used by the Room Search Service. Instead, it emits events that are later consumed by the **Data Hydrator Service**, which revalidates the latest state and applies the required downstream persistence updates.

This separation keeps write-side domain logic independent from asynchronous read-model projection.

---

## Core Functional Areas

### Reservation Management

The Hotel Management Service is responsible for creating and cancelling reservations.

Reservation creation is one of the most consistency-sensitive workflows in the system because inventory must not be oversold and duplicate reservation attempts must be handled safely. The service validates availability against the write-side inventory records, persists the reservation in DynamoDB, and publishes a delayed `reservationCreated` event to **Amazon SQS FIFO**. The delay is aligned with the payment-expiration window so that downstream processing can later determine whether the reservation remained unpaid and should transition to `EXPIRED`.

When a reservation is cancelled, the service updates the write-side reservation state and publishes a `reservationCancelled` event so downstream processors can release availability in the MySQL read model.

### Room Inventory Management

The service owns the write-side inventory records used to validate reservation requests.

These records represent the per-day availability of a specific room type in a given hotel and are the authoritative structure used during reservation creation. They also serve as the basis for downstream read-model projection.

### Room Configuration

The service also owns room-type configuration and hotel room metadata.

This includes data such as:
- room type
- base price
- other room-level operational metadata

These records are maintained on the write side and serve as the source for later read-side projection.

### Pricing Updates

The Hotel Management Service owns pricing changes, including date-specific overrides.

It maintains the baseline room price configuration and any date-specific price overrides that affect nightly sellable inventory. When pricing changes affect room search results, the service publishes a `priceUpdated` event so the **Data Hydrator Service** can refresh the corresponding records in the MySQL read model.

---

## DynamoDB Mapping

The entities below follow a **single-table design** and are stored in a shared DynamoDB table that supports multiple bounded contexts across the [**Hotel CRS**](../../README.md).

The Hotel Management Service relies on the following main write-side record types:
- **Room Inventory**
- **Reservation Idempotency**
- **Reservation**
- **Hotel Room Type**
- **Room Price Override**

---

## Room Inventory

Inventory records represent the per-day availability of a specific room type in a given hotel.

They are the core write-side structure used to validate reservation requests and to derive downstream read models.

- **PK:** `HOTEL#{id}#ROOM#{type}`
- **SK:** `DATE#{yyyy-mm-dd}`

### Attributes
- `total_inventory`: total number of rooms of this type
- `available_inventory`: remaining sellable inventory for that night
- `final_daily_price`: effective price for the given night

### Samples

| PK                        | SK                | total_inventory | available_inventory | final_daily_price |
|---------------------------|-------------------|----------------:|--------------------:|------------------:|
| `HOTEL#123#ROOM#DELUXE`   | `DATE#2026-06-06` |              20 |                   5 |            200000 |
| `HOTEL#444#ROOM#STANDARD` | `DATE#2026-07-07` |             100 |                  42 |             70000 |

### Why this shape?
This layout allows the system to fetch a room type’s daily inventory over a date range using a single partition and ordered sort keys, which fits the reservation access pattern well.

---

## Reservation Idempotency

Idempotency records protect the create-reservation workflow from duplicate submissions caused by client retries, network failures, or repeated submission attempts.

They allow the service to safely detect whether a logically identical request is already in progress or has already completed.

- **PK:** `IDEMPOTENCY#{key}`
- **SK:** `CREATE_RESERVATION`

Where `key` is a deterministic string derived from:
`guest_id + hotel_id + room_type + check_in + check_out`

### Attributes
- `reservation_id`: the reservation associated with this request, once created
- `status`: idempotency processing state, for example `IN_PROGRESS` or `COMPLETED`
- `created_at`: record creation timestamp
- `ttl`: expiration timestamp used for automatic cleanup

### Samples

| PK                                                     | SK                   | reservation_id | status        | created_at             | ttl          |
|--------------------------------------------------------|----------------------|----------------|---------------|------------------------|--------------|
| `IDEMPOTENCY#77777#123#DELUXE#2026-06-10#2026-06-15`   | `CREATE_RESERVATION` | `RES-123`      | `IN_PROGRESS` | `2026-03-16T10:15:00Z` | `1770000000` |
| `IDEMPOTENCY#88888#444#STANDARD#2026-07-01#2026-07-03` | `CREATE_RESERVATION` | `RES-456`      | `COMPLETED`   | `2026-03-16T10:20:00Z` | `1770003600` |

### Why this shape?
Using a deterministic idempotency key ensures that retries for the same logical reservation request resolve to the same DynamoDB item. This allows the service to short-circuit duplicate execution, return an existing result when appropriate, and keep the reservation workflow safe under at-least-once client behavior.

---

## Reservation

Reservation records store the reservation aggregate itself.

They capture the guest, stay period, selected room type, payment-coordination fields, and internal flags needed to manage the reservation lifecycle reliably.

- **PK:** `RESERVATION#{id}`
- **SK:** `METADATA`

### Attributes
- `reservation_id`: unique reservation identifier
- `guest_id`: guest who created the reservation
- `hotel_id`: hotel being booked
- `room_type`: reserved room type
- `check_in_date`: start date of the stay
- `check_out_date`: end date of the stay
- `status`: current reservation status, for example `PENDING_PAYMENT`, `CONFIRMED`, `CANCELLED`, or `EXPIRED`
- `total_price`: total computed price for the full stay
- `payment_intent`: external payment reference identifier
- `payment_expiration`: deadline for completing payment
- `idempotency_key`: reference to the request idempotency key used during creation

### Samples

| PK                | SK         | guest_id  | hotel_id    | room_type  | check_in_date | check_out_date | status            | total_price |
|-------------------|------------|-----------|-------------|------------|---------------|----------------|-------------------|------------:|
| `RESERVATION#123` | `METADATA` | `GUEST#1` | `HOTEL#123` | `DELUXE`   | `2026-06-10`  | `2026-06-15`   | `PENDING_PAYMENT` |     1000000 |
| `RESERVATION#444` | `METADATA` | `GUEST#2` | `HOTEL#444` | `STANDARD` | `2026-07-01`  | `2026-07-03`   | `CONFIRMED`       |      140000 |

### Why this shape?
The reservation aggregate is modeled as a dedicated item keyed by reservation ID because the dominant access pattern is direct lookup and lifecycle updates by reservation identifier. This keeps the write path simple, makes status transitions explicit, and provides a stable anchor for cancellation handling, payment-status coordination, and downstream event publication.

---

## Hotel Room Type

Hotel room type records represent the static configuration of a room offering within a specific hotel.

They define the baseline commercial and descriptive attributes used by other parts of the system, such as pricing, occupancy rules, and room presentation.

- **PK:** `HOTEL#{id}#ROOM#{type}`
- **SK:** `METADATA`

### Attributes
- `base_price`: default nightly price for this room type

### Samples

| PK                        | SK         | base_price |
|---------------------------|------------|-----------:|
| `HOTEL#123#ROOM#DELUXE`   | `METADATA` |     180000 |
| `HOTEL#444#ROOM#STANDARD` | `METADATA` |      70000 |

### Why this shape?
Grouping room type metadata under the hotel and room type identifier provides a stable, direct lookup key for management operations and downstream write-side workflows. It also aligns naturally with related inventory records, which use the same hotel and room type dimensions.

---

## Room Price Override

Room price override records represent date-specific pricing adjustments for a room type in a given hotel.

They allow the system to temporarily replace the base room price for selected dates, supporting seasonal pricing, special events, and commercial promotions.

- **PK:** `HOTEL#{id}#ROOM#{type}#PRICE`
- **SK:** `DATE#{yyyy-mm-dd}`

### Attributes
- `new_price`: overridden nightly price for the given date
- `date`: target date for the override

### Samples

| PK                              | SK                | new_price | date         |
|---------------------------------|-------------------|----------:|--------------|
| `HOTEL#123#ROOM#DELUXE#PRICE`   | `DATE#2026-08-15` |    240000 | `2026-08-15` |
| `HOTEL#444#ROOM#STANDARD#PRICE` | `DATE#2026-12-24` |    110000 | `2026-12-24` |

### Why this shape?
This structure groups all pricing overrides for a specific hotel and room type under a single partition key, while the date-based sort key keeps overrides naturally ordered and easy to query by date. It supports efficient retrieval of override data during inventory generation, pricing recalculation, or room configuration updates.

---

## Published Events

### reservationCreated

Published when a new reservation is created.

**Purpose**
- Schedule delayed payment-expiration validation
- Allow downstream processors to determine whether the reservation should become `EXPIRED`

**Representative payload**
```json
{
  "eventType": "reservationCreated",
  "reservationId": "uuid",
  "hotelId": "uuid",
  "roomType": "DELUXE",
  "checkIn": "2026-04-10",
  "checkOut": "2026-04-15",
  "occurredAt": "2026-03-16T18:30:00Z"
}
```

---

## reservationCancelled

Published when a reservation is cancelled.

**Purpose**
- Notify downstream processors that reserved availability should be released
- Keep the read model aligned with the latest reservation lifecycle state

**Representative payload**
```json
{
"eventType": "reservationCancelled",
"reservationId": "uuid",
"hotelId": "uuid",
"roomType": "DELUXE",
"checkIn": "2026-04-10",
"checkOut": "2026-04-15",
"occurredAt": "2026-03-16T18:45:00Z"
}
```

## priceUpdated

Published when room pricing is changed.

**Purpose**
- Notify downstream processors that the read model must refresh nightly pricing data

**Representative payload**
```json
{
"eventType": "priceUpdated",
"hotelId": "uuid",
"roomType": "DELUXE",
"fromDate": "2026-04-10",
"toDate": "2026-04-15",
"occurredAt": "2026-03-16T19:00:00Z"
}
```

---

## Write-Side Ownership

The Hotel Management Service owns the authoritative hotel-domain write state in DynamoDB.

This includes:
- room inventory records
- reservation idempotency records
- reservation records
- room-type metadata
- pricing override records

The service is responsible for persisting command results on the write side, while asynchronous consumers are responsible for translating relevant changes into search-optimized read models.

---

## Reservation Lifecycle Notes
### Reservation creation and delayed expiration

When a reservation is created, the service publishes the corresponding event before downstream expiration handling occurs. The later expiration decision is intentionally deferred and handled asynchronously after the SQS delay window has passed.

This allows the system to treat payment expiration as a delayed business check rather than as an immediate synchronous decision.

### Reservation cancellation

Cancellation updates the write-side reservation status first. The downstream release of availability in MySQL is handled asynchronously through event consumption.

This keeps write-side correctness separate from read-side propagation.

---

## Boundaries

The Hotel Management Service **does own**:
- reservation creation
- reservation cancellation
- reservation lifecycle state on the write side
- room inventory write-side state 
- room metadata management 
- room pricing updates 
- DynamoDB write-side persistence 
- publication of hotel-domain events

The Hotel Management Service **does not own**:
- payment execution
- Stripe integration
- refund execution 
- MySQL read-model mutation 
- asynchronous projection logic after event publication

Those responsibilities belong to the Payment Service, Room Search Service, and Data Hydrator Service.

---

## Summary

The Hotel Management Service is the primary write-side domain service for hotel operations.

It owns reservation creation and cancellation, reservation-state persistence, room inventory, room configuration, and pricing changes, while delegating asynchronous projection and downstream reconciliation to the event-driven processing layer.