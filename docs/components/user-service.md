## User Service

The User Service owns identity and access-related functionality across the system.  
It is responsible for managing users, authenticating credentials, and enforcing role-based access control for protected operations.

### Responsibilities
- Manage user accounts
- Authenticate users
- Authorize access to protected functionality
- Enforce RBAC rules for system roles

### Supported roles
- **Guest**
- **Admin**
- **Receptionist**

### Primary data dependency
- **DynamoDB** as the source of truth for user identity and role data

---

## DynamoDB Mapping

The entities below follow a **single-table design** and are stored in a shared DynamoDB table that supports multiple bounded contexts across the [**Hotel CRS**](../../README.md).

The User Service relies on a single primary write-side record type:

- **User**, to store identity, credentials, and role assignment data

---

## User

User records represent the identity and access profile of a system user.  
They are used to authenticate incoming requests and determine what actions a user is allowed to perform based on their assigned role.

- **PK:** `USER#{email}`
- **SK:** `METADATA`

### Attributes
- `email`: unique user identifier
- `password`: hashed user password
- `role`: assigned system role
- `hotel_id`: related hotel identifier for hotel-scoped staff roles such as `ADMIN` and `RECEPTIONIST`

### Samples

| PK                            | SK         | password          | role           | hotel_id    |
|-------------------------------|------------|-------------------|----------------|-------------|
| `USER#guest@example.com`      | `METADATA` | `hashed_password` | `GUEST`        | `null`      |
| `USER#admin@hotel123.com`     | `METADATA` | `hashed_password` | `ADMIN`        | `HOTEL#123` |
| `USER#reception@hotel123.com` | `METADATA` | `hashed_password` | `RECEPTIONIST` | `HOTEL#123` |

### Why this shape?
Using the user email as the partition key allows efficient direct lookup during authentication, since email is the natural login identifier in the system. The `METADATA` sort key keeps the structure consistent with the broader single-table design, while the stored role and optional hotel scope provide the information needed for authorization and RBAC enforcement.