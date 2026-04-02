# MySQL Read Model

The MySQL read model exists to support **fast, query-optimized hotel search** without placing read pressure on the write-side system.

It is designed around **precomputed nightly availability**, so search requests can be answered efficiently with simple SQL aggregation over a date range instead of reconstructing state from the write model.

The read side also includes a small supporting ledger table used to guarantee **idempotent projection handling** when asynchronous events are applied to MySQL.

---

## Read-Side Tables

The read model currently includes two main tables:

- `available_room_night` — the core search projection
- `processed_event` — the projection idempotency ledger

---

## `available_room_night`

`available_room_night` is the **core search table** of the read layer.

It stores one row per:

- hotel
- room type
- date

Each row represents the **remaining sellable availability** and the **effective nightly price** for a specific room type in a specific hotel on a specific calendar date.

In other words, this table is the read-optimized projection that allows the system to answer hotel search requests quickly and predictably.

---

### Purpose

The table exists to:

- store **precomputed nightly availability** for each hotel and room type
- support **low-latency search** across check-in / check-out ranges
- enable **SQL-based aggregation** for total-stay pricing
- support optional filtering without querying the write-side store
- keep the search flow isolated from DynamoDB and other write-side concerns

This makes the table especially suitable for the most common read path in the system:  
**"Find me available room types for this hotel and stay duration."**

---

### Representative Columns

| Column            | Type          | Description                                                   |
|-------------------|---------------|---------------------------------------------------------------|
| `hotel_id`        | `CHAR(36)`    | Identifier of the hotel                                       |
| `room_type`       | `VARCHAR(50)` | Logical room type (for example `STANDARD`, `DELUXE`, `SUITE`) |
| `available_date`  | `DATE`        | The calendar date for which availability is recorded          |
| `available_count` | `INT`         | Remaining sellable inventory for that room type on that date  |
| `price`           | `BIGINT`      | Effective nightly price for that room type on that date       |

---

### Conceptual Meaning

Each row answers the question:

> "For hotel **H**, room type **R**, on date **D**, how many units are still available and what is the applicable nightly price?"

This row-level granularity allows the system to compose multi-night search results by aggregating consecutive dates.

For example, a 3-night stay is evaluated by checking that the requested room type has availability on **all required nights**, and then summing the nightly `price` values to produce the total stay cost.

---

### What This Table Enables

Using `available_room_night`, the system can answer:

- whether a room type is available for the **entire requested stay**
- the **total price** across all requested nights
- whether the room satisfies optional filters such as room type or price range
- which room types should appear in paginated search results

This is typically done by:

1. filtering rows by `hotel_id` and requested date range
2. keeping only rows with `available_count > 0`
3. grouping by hotel and room type
4. verifying that all required nights are present
5. summing nightly prices into a total-stay price

---

### Example Interpretation

Suppose the user searches for:

- hotel: `H1`
- check-in: `2026-04-10`
- check-out: `2026-04-13`
- room type: `DELUXE`

The query inspects the rows for:

- `2026-04-10`
- `2026-04-11`
- `2026-04-12`

If all three dates exist with positive availability, then that room type is considered available for the stay.

The total stay price is computed as the sum of the `price` values for those three rows.

---

### Architectural Role

`available_room_night` belongs to the **read side** of the system.

It is not the source of truth for reservations or inventory ownership.  
Instead, it is a **projection** built for search efficiency.

Write-side changes such as:

- reservation creation
- reservation cancellation
- inventory adjustments
- pricing updates

are reflected into this table asynchronously through the projection flow.

That means the table is specifically designed for **query efficiency**, while the write side remains responsible for correctness and state ownership.

---

## `processed_event`

`processed_event` is a supporting ledger table used to guarantee **idempotent projection handling** in the MySQL read model.

Because projection events are consumed from Amazon SQS with **at-least-once delivery semantics**, the same logical read-model effect may be delivered more than once. In addition, different event envelopes may sometimes correspond to the same business action.

To protect the read model from duplicate mutations, the Data Hydrator derives a stable `projection_key` and writes it into this table before applying the corresponding read-side update.

The `projection_key` identifies the **logical projection effect** rather than only the transport-level event identity.

Examples:

- `RESERVATION_CREATED#<reservation_id>`
- `RESERVATION_EXPIRED#<reservation_id>`
- `PAYMENT_CONFIRMED#<reservation_id>`
- `PRICE_OVERRIDE_APPLIED#<hotel_id>#<room_type>#<date>`

If the same logical effect is received again, the ledger prevents the mutation from being applied more than once.

---

### Purpose

The table exists to:

- guarantee idempotent projection handling
- prevent duplicate state mutations in MySQL
- track which logical read-side effects have already been applied
- provide a minimal audit trail for projection processing

---

### Representative Columns

| Column           | Type           | Description                                                      |
|------------------|----------------|------------------------------------------------------------------|
| `projection_key` | `VARCHAR(100)` | Stable identifier of the logical projection effect               |
| `event_id`       | `CHAR(36)`     | Transport-level identifier of the event that triggered the write |
| `event_type`     | `VARCHAR(100)` | Type of event processed by the hydrator                          |
| `processed_at`   | `TIMESTAMP`    | Timestamp when the projection effect was committed               |

---

### Conceptual Meaning

Each row in `processed_event` represents one logical read-model effect that has already been applied successfully.

The table does not answer only whether a specific message was seen before.  
It answers whether a specific projection effect has already been persisted in the read model.

This distinction is important because more than one event may sometimes correspond to the same business action while carrying different `event_id` values.

---

### Transactional Rule

The ledger insert and the corresponding read-model mutation must be executed in the same MySQL transaction.

This ensures that:

- if the ledger row is inserted but the business update fails, the transaction rolls back
- if the read-model update succeeds, the corresponding projection key is committed with it
- duplicate delivery cannot cause the same logical effect to be applied twice

This transactional coupling is what gives the projection layer real idempotency.

---

## Summary

The MySQL read model contains:

- `available_room_night` as the core query-optimized search projection
- `processed_event` as the supporting idempotency ledger for safe asynchronous updates

Together, these tables allow the system to serve hotel availability queries efficiently while protecting the read model from duplicate event application.