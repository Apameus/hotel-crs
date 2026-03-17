# Hotel Central Reservation System (Hotel CRS) — Architecture

## High-Level Design

![Hotel CRS High-Level Architecture](./assets/hotel-crs-v1-system-design.png)

The diagram above shows the current **v1 high-level architecture** of the system.

Hotel CRS is designed as a **production-oriented backend system** with a clear separation between:
- **request routing**
- **domain services**
- **write-side ownership**
- **read-side optimization**
- **asynchronous event-driven projection**

---

## Architectural Overview

At a high level, the platform follows this flow:

1. **Clients** interact with the system through an **API Gateway**
2. The gateway routes requests to the appropriate backend service
3. Critical write-side state is owned by **DynamoDB**
4. Search-oriented read traffic is served from a **MySQL read model**
5. **Amazon SQS** carries projection events from the write side to the read side
6. The **Data Hydrator** consumes these events, evaluates whether projection changes are required, and updates MySQL or DynamoDB respectively

This architecture allows the system to optimize for two different goals at the same time:

- **stronger consistency on the write side**, especially for reservation creation and payment-controlled flows
- **low-latency, scalable reads** for room search through a dedicated read model

---

## Components

| Component                                                              | Main Responsibility                                | Primary Data / Integration |
|------------------------------------------------------------------------|----------------------------------------------------|----------------------------|
| [**API Gateway**](components/api-gateway.md)                           | Entry point and request routing                    | External edge              |
| [**Room Search Service**](components/room-search-service.md)           | Search and filtering                               | MySQL read replicas        |
| [**Hotel Management Service**](components/hotel-management-service.md) | Room management, Ρricing, Reservation lifecycle    | DynamoDB, SQS              |
| [**Payment Service**](components/payment-service.md)                   | Payment processing and payment state transitions   | Stripe, DynamoDB, SQS      |
| [**User Service**](components/user-service.md)                         | Users, authentication, and RBAC                    | DynamoDB                   |
| [**Data Hydrator**](components/data-hydrator.md)                       | Event consumption and read-model hydration         | SQS, MySQL write node      |

---

## Persistence Model

Hotel CRS uses a **CQRS-style architecture**.

### DynamoDB — Write Side / Source of Truth

DynamoDB owns the write side for core domain state.

This includes data such as:
- reservations
- payment-related state
- users and authorization data
- hotel-management state
- inventory and pricing configuration

**Why DynamoDB**
- high scalability
- predictable horizontal growth
- strong fit for write-side ownership and domain-driven access patterns
- efficient support for service-level ownership over critical operational state

### MySQL — Read Side / Query Model

MySQL stores query-optimized data for room search.

The most important read-side concept is:

- **available room nights**

This model is specifically shaped to support:
- low-latency room search
- date-range availability lookups
- filtering by room type and price
- scalable read distribution through replicas

More details [**here**](mysql-read-model.md).

### MySQL Replication

MySQL replication is used to separate:
- the **write node** updated by the Data Hydrator
- the **read replicas** used by the Room Search Service

This reduces contention and helps scale the dominant search workload.

---

## Read/Write Consistency Model

The system deliberately uses **different consistency strategies** for different concerns.

### Write Side

The write side favors **stronger consistency**, especially during:
- reservation creation
- payment state transitions
- inventory-affecting state changes
- user and authorization updates

Critical business state is committed first to the write-side source of truth before it becomes visible through the asynchronous read model.

### Read Side

The read side accepts **eventual consistency** because:
- it allows asynchronous projection through SQS and the Data Hydrator
- it improves search scalability
- it avoids coupling room search performance directly to transactional write flows

This is a deliberate trade-off, not an accidental one.

---

## Why This Design Works

This architecture provides several important system benefits.

### Scalability
- Search can scale independently from write flows
- Replicated services and replicated reads support high traffic
- DynamoDB supports write-side growth and large user volume

### Low Latency
- Room search is served from a query-optimized MySQL read model
- Search avoids complex write-side joins or transactional bottlenecks

### Clear Ownership
- DynamoDB owns authoritative write-side state
- MySQL owns search-oriented read-side projections
- Service boundaries map cleanly to domain responsibilities

---

## Scope Notes

This document describes the **v1 architectural direction**, not a claim that every advanced operational feature is already implemented.

The first milestone is intentionally scoped to establish:
- a working core
- credible service boundaries
- scalable persistence decisions
- a realistic path for future evolution

Capabilities such as richer reconciliation, advanccing strategies, broader observability, or more sophisticated event choreography can be layered on top of this foundation in later iterations.