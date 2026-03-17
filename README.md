# Hotel Central Reservation System (Hotel CRS)

## Overview

Hotel Central Reservation System (**Hotel CRS**) is a **production-oriented backend project** focused on building the core of a scalable and resilient hotel reservation platform.
At its core, the system models inventory at the **room-type level** rather than the individual physical room level, enabling a simpler and more scalable reservation flow for the initial milestone.

For a more detailed breakdown of the system design, see [**`architecture.md`**](docs/architecture.md).

---

## Features

* Search rooms by **hotel**, **check-in/check-out dates**, and optional filters such as **room type** and **price**
* Manage room inventory and room-related data
* Create reservations and track reservation history
* Support payment flows with timeout-aware handling
* Manage users with **RBAC** roles such as **Guest**, **Admin**, and **Receptionist**
* Provide a foundation for richer filters, and future domain expansion

---

## System Benefits

* **Scalable by design** through service separation and replication-ready architecture
* **Low-latency search** with a pre-computed read layer
* **Strong consistency** for critical reservation workflows
* **High availability** and horizontal growth potential
* **Production-oriented design** with clear service boundaries and persistence responsibilities

---

## Tech Stack

* Java
* Spring Boot
* DynamoDB
* MySQL
* jOOQ
* Amazon SQS
* Localstack
* Docker / Docker Compose
* Testcontainers
* Kubernetes
* CI/CD

---

## Project Status

### In Progress

* SQS-based projection flow
* Basic room price engine
* User module with JWT and RBAC
* Kubernetes manifests
* CI/CD pipeline
