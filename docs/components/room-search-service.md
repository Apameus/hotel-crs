# Room Search Service
The Room Search Service is responsible for the most read-heavy workload in the system.

**Responsibilities**
- Search room availability by hotel and stay dates
- Apply optional filters such as room type and price
- Query the MySQL read model for low-latency responses

**Why it exists separately**
- Search is the dominant operation in a reservation platform
- Isolating search allows the system to scale independently for heavy read traffic
- The service can be tuned around query efficiency and cache-friendly access patterns

**Primary data dependency**
- **MySQL read replicas**

---

## Query Patterns
### Search available rooms for a stay

This is the most important query in the system !

**Goal**
Return room types that are available for **every night** in the requested date range.

**Representative SQL**
```sql
SELECT
    hotel_id,
    room_type,
    SUM(price) AS total_price
FROM available_room_night
WHERE hotel_id = :hotelId
  AND available_date >= :checkIn
  AND available_date < :checkOut
  AND available_count > 0
GROUP BY hotel_id, room_type
HAVING COUNT(available_date) = DATEDIFF(:checkOut, :checkIn);
```

**Optional filters**
- `room_type = :roomType`
- `SUM(price) >= :minPrice`
- `SUM(price) <= :maxPrice`

This query model aligns directly with the room-type inventory assumption used by the system.

---

Find the [**MySQL Model**](../mysql-read-model.md) here.