## Data Hydrator

The Data Hydrator is the internal asynchronous component of **Hotel CRS** that consumes SQS events, validates the latest authoritative state in DynamoDB, performing selected workflow-driven reservation state transitions when required, and idempotently updates the MySQL read model. 

[//]: # (It exists to keep search data eventually consistent with reservation, cancellation, payment, and pricing changes, while also handling a few workflow transitions such as payment expiration and reservation confirmation.)

**Responsibilities**
- Consume projection and workflow events from **Amazon SQS**
- Translate write-side events into read-side updates
- Apply idempotent updates to the **MySQL read model**
- Perform selected reservation state transitions in **DynamoDB**
- Keep the search layer aligned with reservation and pricing changes

**Architectural role**
- Acts as the bridge between the authoritative write side and the precomputed read side
- Supports eventual consistency for search and query operations
- Centralizes read-model synchronization logic outside the domain services

**Primary data dependencies**
- **Amazon SQS**
- **DynamoDB**
- **MySQL write node**

---

## Projection Flow

The current architecture uses two **Amazon SQS** queues as the transport layer between write-side services and the Data Hydrator:
an **SQS FIFO** queue for the main domain events and a **standard SQS** queue specifically for `RESERVATION_CREATED` events.

### Flow
1. A write-side operation succeeds in the authoritative service
2. A projection or workflow event is published to the appropriate **Amazon SQS** queue
3. The Data Hydrator consumes the message
4. The Data Hydrator evaluates the current reservation or pricing state
5. The required idempotent updates are applied to **DynamoDB** and/or **MySQL**
6. Replication makes the updated state available to MySQL read replicas
7. The search flow serves the refreshed read-side state

### Benefits
- Decouples domain writes from read-model maintenance
- Keeps the v1 architecture simple and operationally lightweight
- Avoids introducing **DynamoDB Streams** and **Lambda** too early
- Preserves a clean path toward more advanced event-driven evolution later

---

## Events

### ReservationCreated

When a reservation is requested through the [**Hotel Management Service**](hotel-management-service.md), 
a `RESERVATION_CREATED` message is published to the **standard SQS** queue with a 'DelaySeconds' equal to the payment expiration.

When the Data Hydrator receives this event, it performs the following steps:

1. Load the reservation from **DynamoDB** using the `reservationId`
2. If the reservation is not found, treat the event as non-actionable, log a warning, and delete the message
3. If the reservation exists, inspect its current status
4. If the status is `CONFIRMED` or `CANCELLED`, delete the message
5. If the status is `PENDING_PAYMENT`, treat the payment window as expired and update the reservation status to `EXPIRED`
6. Delete the message after the workflow is completed

This flow allows delayed payment expiration handling without requiring a dedicated scheduler.

```mermaid
sequenceDiagram
    participant DataHydrator
    participant SQS
    participant DynamoDB

    DataHydrator ->> DynamoDB: find reservation by id
    alt reservation not found
        DataHydrator ->> DataHydrator: log warning
        DataHydrator ->> SQS: delete message
    else
        DataHydrator ->> DataHydrator: evaluate reservation status
        critical CONFIRMED | CANCELLED
            DataHydrator ->> SQS: delete message
        option PENDING_PAYMENT
            DataHydrator ->> DynamoDB: update status to `EXPIRED`
            DataHydrator ->> SQS: delete message
        end
    end   
```

### ReservationConfirmed

When a payment success event is processed by the [**Payment Service**](payment-service.md), the service publishes a `RESERVATION_CONFIRMED`
event to Data Hydrator queue.

When the Data Hydrator receives this event, it performs the following steps:

1. Load the reservation from DynamoDB using the `reservationId`
2. If the reservation is not found, log an error and leave the message unacknowledged so it can be retried and eventually routed to the DLQ
3. If the reservation exists, inspect its current status
4. if the status is `CONFIRMED`, delete the message
5. If the status is `CANCELLED`, trigger the refund flow and delete the message
6. If the status is `PENDING_PAYMENT` then:
    - update the reservation status to CONFIRMED in an idempotent way
    - decrement MySQL availability in an idempotent way
    - delete the message
      
This event finalizes the reservation and projects the confirmed booking into the search model.

```mermaid
sequenceDiagram
    participant DataHydrator
    participant SQS
    participant DynamoDB
    participant MySQL

    DataHydrator ->> DynamoDB: find reservation by id
    alt reservation not found
        DataHydrator ->> DataHydrator: log error
    else
        DataHydrator ->> DataHydrator: evaluate reservation status
        critical CONFIRMED
            DataHydrator ->> SQS: delete message
        option CANCELLED
            DataHydrator ->> DataHydrator: trigger refund flow (future)
            DataHydrator ->> SQS: delete message
        option PENDING_PAYMENT
            DataHydrator ->> DynamoDB: update status to `CONFIRMED`
            DataHydrator ->> MySQL: decrement inventory idempotently
            DataHydrator ->> SQS: delete message
        end
    end 
```

### ReservationCancelled

When a user requests a reservation cancellation, that event is published to the DataHydrator SQS queue, and upon
receiving such event, DataHydrator does the following:
1. DataHydrator tries to find the Reservation object in DynamoDB using the `reservationId` field
2. of the Reservation object was not found in DynamoDB, then it means that something is off with the
   System and so an error log is performed and the SQS message is not being deleted
   (so it will reprocessed till it will go to the DLQ)
3. then the Reservation status is checked
4. if the status is `CANCELLED` then the SQS message is just deleted
5. if the status is `CONFIRMED` then the following are performed:
    - the status is updated to `CANCELLED`
    - MySQL inventory is being reverted/increased
    - the SQS message is deleted
6. if the status is `PENDING_PAYMENT` then the following are performed:
    - the status is updated to 'CANCELLED'
    - the SQS message is deleted

```mermaid
sequenceDiagram
    participant DataHydrator
    participant SQS
    participant DynamoDB
    participant MySQL
    
    DataHydrator ->> DynamoDB: find reservation by id
    alt reservation not found
        DataHydrator ->> DataHydrator: log error
    else
        DataHydrator ->> DataHydrator: check reservation status
        critical CANCELLED
            DataHydrator ->> SQS: delete message
        option CONFIRMED
            DataHydrator ->> DynamoDB: idempotent update status to `CANCELLED`
            DataHydrator ->> MySQL: idempotent increase inventory
            DataHydrator ->> SQS: delete message    
        option PENDING_PAYMENT
            DataHydrator ->> DynamoDB: idempotent update status to `CANCELLED`
            DataHydrator ->> SQS: delete message
        end
    end    
```

### RoomPriceOverride

When a room pricing override is created by the [**Hotel Management Service**](hotel-management-service.md),
a `ROOM_PRICE_OVERRIDE` event is published to the SQS.

When the Data Hydrator receives this event, it performs the following steps:
1. Load the effective pricing data from the write side
2. Validate the target hotel, room type, and date range
3. Apply the price update to the affected rows in the MySQL read model
4. Perform the update in an idempotent way so repeated delivery does not corrupt the read state
5. Delete the message once the projection succeeds

This event keeps the read model aligned with the latest room pricing without requiring search requests to resolve overrides directly from DynamoDB.---

---

## Projection Idempotency

When the Data Hydrator applies a MySQL read-model mutation, it does not rely only on the transport-level `event_id` or SQS message identifier.

Instead, it derives a stable `projection_key` that identifies the logical read-side effect being applied.  
This key is persisted in the `processed_event` ledger table before the corresponding MySQL mutation is executed.

Examples:

- `RESERVATION_CONFIRMED#<reservation_id>`
- `RESERVATION_CANCELLED#<reservation_id>`
- `ROOM_PRICE_OVERRIDE#<hotel_id>#<room_type>#<date>`

This prevents semantically equivalent events from applying the same read-side mutation more than once, even if they arrive with different event identifiers.

The ledger insert and the read-model update must be executed in the same MySQL transaction.

---

## Query Patterns

### A) Decrement availability after reservation confirmation

When a reservation is confirmed, the read model must decrement availability across the requested stay.

**Representative update shape**
```sql
BEGIN
INSERT INTO processed_event (projection_key, event_id, event_type, processed_at)
VALUES (:projectionKey, :eventId, :eventType, NOW());
   
UPDATE available_room_night
SET available_count = available_count - 1
WHERE hotel_id = :hotelId
  AND room_type = :roomType
  AND available_date >= :checkIn
  AND available_date < :checkOut;
END
```

This update is performed by the Data Hydrator after the authoritative reservation state has been validated.

---

### B) Restore availability after cancellation

For a successful cancellation/refund flow, the read model can increment availability back for the affected dates.

**Representative update shape**
```sql
BEGIN
INSERT INTO processed_event (projection_key, event_id, event_type, processed_at)
VALUES (:projectionKey, :eventId, :eventType, NOW());
   
UPDATE available_room_night
SET available_count = available_count + 1
WHERE hotel_id = :hotelId
  AND room_type = :roomType
  AND available_date >= :checkIn
  AND available_date < :checkOut;
END
```
This keeps the search model consistent with the latest reservation lifecycle state.

--- 

### C) Apply price overrides to the read model

When a room type receives a price override for specific dates, the read model must be updated so future search results return the correct nightly and total stay price.

**Representative update shape**
```sql
BEGIN
INSERT INTO processed_event (projection_key, event_id, event_type, processed_at)
VALUES (:projectionKey, :eventId, :eventType, NOW());
   
UPDATE available_room_night
SET price = :newPrice
WHERE hotel_id = :hotelId
    AND room_type = :roomType
    AND available_date >= :fromDate
    AND available_date < :toDate;
END
```

This update is typically triggered by a room-pricing change on the write side and then propagated through the SQS → Data Hydrator flow into MySQL.
In practice, this keeps the search layer aligned with the latest effective pricing without requiring search requests to resolve overrides directly from the write store.

---

Find the [**MySQL Model**](../mysql-read-model.md) here.
