## Hotel Management Service

The Hotel Management Service owns the core hotel-domain write workflows.

It is responsible for reservation lifecycle initiation, room inventory configuration, and pricing updates. It acts as the primary write-side service for hotel operational data and publishes domain events that are later consumed asynchronously by downstream processors.

**Responsibilities**
- Create and cancel reservations
- Manage room types and room-related metadata
- Manage room pricing updates and date-specific price overrides
- Persist authoritative hotel-domain write state
- Publish domain events to **Amazon SQS FIFO** for downstream processing

**Primary dependencies**
- **DynamoDB** for write-side state ownership
- **Amazon SQS FIFO** for asynchronous event publishing

---

## Role in the Architecture

The Hotel Management Service is the main write-side entry point for hotel operations.

It owns commands that modify reservation and room-management state, but it does not directly maintain the MySQL read model used by the Room Search Service. Instead, it emits events that are later consumed by the **Data Hydrator Service**, which revalidates the latest state and applies the required downstream persistence updates.

This separation keeps write-side domain logic independent from asynchronous read-model projection.

---

## Core Functional Areas

### Reservation Management

The Hotel Management Service is responsible for creating and cancelling reservations.

When a reservation is created, the service persists the reservation in DynamoDB and publishes a delayed `reservationCreated` event to **Amazon SQS FIFO**. The delay is aligned with the payment-expiration window so that downstream processing can later determine whether the reservation remained unpaid and should transition to `EXPIRED`.

When a reservation is cancelled, the service updates the write-side reservation state and publishes a `reservationCancelled` event so downstream processors can release availability in the MySQL read model.

### Room Configuration

The service also owns room-type configuration and hotel room metadata.

This includes data such as:
- room type
- base price
- capacity
- amenities
- other room-level operational metadata

These records are maintained on the write side and serve as the source for later read-side projection.

### Pricing Updates

The Hotel Management Service owns pricing changes, including date-specific overrides.

When pricing changes affect room search results, the service publishes a `priceUpdated` event so the **Data Hydrator Service** can refresh the corresponding records in the MySQL read model.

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

**reservationCancelled**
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

---

### priceUpdated

Published when room pricing is changed.

Purpose

Notify downstream processors that the read model must refresh nightly pricing data

Representative payload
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

The Hotel Management Service owns the authoritative write-side hotel-domain state in DynamoDB.

This includes:
- reservation records
- room-type metadata
- pricing override records

The service is responsible for persisting command results on the write side, while asynchronous consumers are responsible for translating relevant changes into search-optimized read models.

---

Reservation Lifecycle Notes
Reservation creation and delayed expiration

When a reservation is created, the service publishes the corresponding event before downstream expiration handling occurs. The later expiration decision is intentionally deferred and handled asynchronously after the SQS delay window has passed.

This allows the system to treat payment expiration as a delayed business check rather than as an immediate synchronous decision.

Reservation cancellation

Cancellation updates the write-side reservation status first. The downstream release of availability in MySQL is handled asynchronously through event consumption.

This keeps write-side correctness separate from read-side propagation.

---

Boundaries
The Hotel Management Service **does own**:
- reservation creation
- reservation cancellation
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

It owns reservation creation, cancellation, room configuration, and pricing changes, while delegating asynchronous projection and downstream reconciliation to the event-driven processing layer.