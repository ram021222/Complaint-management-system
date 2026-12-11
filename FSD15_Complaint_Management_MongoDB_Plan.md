# FSD-15 – Complaint Management System
## MongoDB Database Plan

> This is a proposed database design for the FSD-15 assignment. The assignment specifies USER and SUPPORT roles, JWT authentication, database persistence for complaints and feedback, complaint creation and status updates, and the rule that feedback can be submitted only after a complaint is marked as CLOSED. The collection structure below is a practical implementation plan, not a schema prescribed by the assignment.

## 1. Collections and sample-document overview

| # | Collection name | Main purpose | Important fields |
|---|---|---|---|
| 1 | `users` | Stores USER and SUPPORT accounts used for login and role-based authorization. | `_id`, `name`, `email`, `passwordHash`, `role`, `createdAt`, `updatedAt` |
| 2 | `complaints` | Stores complaints raised by users and their current resolution status. | `_id`, `title`, `description`, `userId`, `status`, `handledBy`, `createdAt`, `updatedAt`, `closedAt` |
| 3 | `feedback` | Stores feedback submitted by users after their complaints are closed. | `_id`, `complaintId`, `userId`, `rating`, `comment`, `createdAt` |

### Suggested status values

- `OPEN` – a complaint has been submitted and is awaiting support action.
- `IN_PROGRESS` – support staff is working on the complaint.
- `CLOSED` – the complaint has been marked as resolved/closed.

The assignment requires support staff to update complaint status and specifically names `CLOSED` as the status required before feedback can be submitted. The other status names above are suggested implementation values, not values prescribed by the assignment.

## 2. Collection purpose

| Collection name | Purpose of the collection |
|---|---|
| `users` | Holds account details and the role (`USER` or `SUPPORT`). The backend uses the role to restrict endpoints and dashboard access. Store only a password hash, never a plain-text password. |
| `complaints` | Holds complaint details, the user reference, and the current status. It is the source of truth for the complaint's current resolution state. The `handledBy` reference can identify the support staff member who last handled the complaint. |
| `feedback` | Holds the rating/comment submitted by a user for a closed complaint. The backend must verify that the complaint belongs to the authenticated user and has status `CLOSED` before accepting feedback. |

## 3. Simple ER diagram

MongoDB is document-oriented, so this is a logical relationship diagram rather than a relational SQL schema.

```mermaid
erDiagram
    USERS ||--o{ COMPLAINTS : "raises"
    USERS ||--o{ COMPLAINTS : "handles"
    USERS ||--o{ FEEDBACK : "submits"
    COMPLAINTS ||--o| FEEDBACK : "receives"

    USERS {
        ObjectId _id PK
        string name
        string email
        string passwordHash
        string role
    }

    COMPLAINTS {
        ObjectId _id PK
        string title
        string description
        ObjectId userId FK
        string status
        ObjectId handledBy FK
        date closedAt
    }

    FEEDBACK {
        ObjectId _id PK
        ObjectId complaintId FK
        ObjectId userId FK
        number rating
        string comment
        date createdAt
    }
```

## 4. Relationship table

| Relation (between collections) | Type | Field |
|---|---|---|
| `users` → `complaints` (user raises complaints) | One-to-Many (1:N) | `complaints.userId` references `users._id` |
| `users` → `complaints` (support staff handles complaints) | One-to-Many (1:N) | `complaints.handledBy` references `users._id` |
| `users` → `feedback` (user submits feedback) | One-to-Many (1:N) | `feedback.userId` references `users._id` |
| `complaints` → `feedback` (complaint receives feedback) | One-to-One (1:0..1) | `feedback.complaintId` references `complaints._id` |

The one-feedback-per-complaint relationship is a suggested design choice. If the application should allow multiple feedback submissions for one complaint, change this relationship to One-to-Many and remove the unique constraint on `feedback.complaintId`.

## 5. Sample MongoDB documents

The examples below show the intended document shape. MongoDB `ObjectId` values are represented as 24-character strings in JSON; convert them to actual `ObjectId` values when inserting if your application uses BSON references.

### `users`

```json
{
  "_id": "665000000000000000000001",
  "name": "Asha User",
  "email": "asha@example.com",
  "passwordHash": "$2b$10$exampleHashedPassword",
  "role": "USER",
  "createdAt": "2026-12-01T10:00:00.000Z",
  "updatedAt": "2026-12-01T10:00:00.000Z"
}
```

A support account uses the same structure with `"role": "SUPPORT"`.

### `complaints`

```json
{
  "_id": "666000000000000000000001",
  "title": "Unable to access student portal",
  "description": "The student portal shows an error when I try to log in.",
  "userId": "665000000000000000000001",
  "status": "CLOSED",
  "handledBy": "665000000000000000000002",
  "createdAt": "2026-12-01T10:15:00.000Z",
  "updatedAt": "2026-12-01T11:30:00.000Z",
  "closedAt": "2026-12-01T11:30:00.000Z"
}
```

### `feedback`

```json
{
  "_id": "667000000000000000000001",
  "complaintId": "666000000000000000000001",
  "userId": "665000000000000000000001",
  "rating": 5,
  "comment": "The issue was resolved. Thank you for the support.",
  "createdAt": "2026-12-01T12:00:00.000Z"
}
```

## 6. Important implementation rules

1. **Authentication:** Register users and hash passwords (for example, with bcrypt). Issue a JWT after successful login. Never store a plain-text password.
2. **Authorization:** Every protected backend route must validate the JWT. Then check the user's role on the server. Hiding a frontend button is not security.
3. **User ownership:** A USER may raise complaints and view only their own complaints. Do not trust a `userId` supplied by the browser; derive it from the authenticated user.
4. **Support permissions:** Only a SUPPORT user may view all complaints and update complaint status. Set `handledBy` from the authenticated support user, not from request input.
5. **Feedback after closure (critical):** Before creating feedback, fetch the complaint from MongoDB and verify that its status is `CLOSED`. If it is not `CLOSED`, reject the request. Also verify that the complaint belongs to the authenticated user. Enforce these checks in the backend, not only in the UI.
6. **One feedback per complaint:** If following the suggested one-feedback-per-complaint design, create a unique index on `feedback.complaintId` and reject duplicate feedback submissions.
7. **Dynamic status:** Read complaint status from MongoDB for every relevant API response. Do not hardcode status in the frontend or keep the only copy in memory.
8. **Database persistence:** Store all complaint and feedback data in MongoDB. Do not use hardcoded or in-memory storage as the source of application data.
9. **Sensitive configuration:** Use environment variables for database connection strings, JWT secrets, and other sensitive configuration.
10. **Indexes:** Add a unique index on `users.email`; add indexes on `complaints.userId`, `complaints.status`, and `feedback.complaintId`.

## 7. Suggested MongoDB indexes

| Collection | Index | Reason |
|---|---|---|
| `users` | `{ "email": 1 }` unique | Prevent duplicate accounts and speed up login lookup. |
| `complaints` | `{ "userId": 1, "createdAt": -1 }` | Fetch a user's complaints efficiently. |
| `complaints` | `{ "status": 1, "createdAt": -1 }` | Allow support staff to filter complaints by status. |
| `feedback` | `{ "complaintId": 1 }` unique | Enforce one feedback document per complaint. |
| `feedback` | `{ "userId": 1, "createdAt": -1 }` | Fetch feedback submitted by a user efficiently. |

## 8. Scope notes

- The assignment explicitly requires the `USER` and `SUPPORT` roles; do not add an `ADMIN` role unless you have a separate requirement.
- The assignment requires complaint submission, complaint status updates by SUPPORT, and feedback only after a complaint is `CLOSED`.
- The assignment does not prescribe exact complaint status names other than `CLOSED`. `OPEN` and `IN_PROGRESS` are suggested values for a practical workflow.
- The assignment does not explicitly require a separate complaint-status history collection, complaint reopening, or multiple feedback entries. Add these only if your project scope is extended.
- The key evaluation points are correct state enforcement, role-based access control, database persistence, and end-to-end integration.
