## Room Management Service

The Room Management Service owns room-related configuration and pricing metadata across the system.  
It is responsible for managing room types, maintaining room-level commercial attributes, and defining pricing overrides that affect nightly sellable inventory.

### Responsibilities
- Manage room types and room-related metadata
- Maintain room pricing configuration, including date-specific price overrides
- Handle write-side updates that affect room inventory configuration
- Publish room changes that may impact the read model

### Primary data dependencies
- **DynamoDB** as the write-side source of truth
- **Amazon SQS** for asynchronous projection of relevant changes

---

## DynamoDB Mapping

The entities below follow a **single-table design** and are stored in a shared DynamoDB table that supports multiple bounded contexts across the [**Hotel CRS**](../../README.md).

The Room Management Service relies on two main write-side record types:

- **Hotel Room Type**, to store the static metadata of a room type within a hotel
- **Room Price Override**, to store date-specific pricing adjustments for a given room type

---

## Hotel Room Type

Hotel room type records represent the static configuration of a room offering within a specific hotel.  
They define the baseline commercial and descriptive attributes used by other parts of the system, such as pricing, occupancy rules, and room presentation.

- **PK:** `HOTEL#{id}#ROOM#{type}`
- **SK:** `METADATA`

### Attributes
- `base_price`: default nightly price for this room type
- `capacity`: maximum supported occupancy
- `amenities`: list of amenities associated with the room type

### Samples

| PK                        | SK         | base_price | capacity | amenities                         |
|---------------------------|------------|-----------:|---------:|-----------------------------------|
| `HOTEL#123#ROOM#DELUXE`   | `METADATA` |     180000 |        3 | `["WIFI", "SEA_VIEW", "BALCONY"]` |
| `HOTEL#444#ROOM#STANDARD` | `METADATA` |      70000 |        2 | `["WIFI", "AIR_CONDITIONING"]`    |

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

## Notes

The pricing model is still evolving. In the current design, the Room Management Service owns the authoritative room configuration and override definitions, while downstream components are responsible for applying those changes to the reservation-facing read model or nightly inventory records.