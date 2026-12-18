# Complaint Management System - FSD-15

Complaint tracking with separate React/Vite frontend and Spring Boot backend, JWT authentication, role-based authorization, MongoDB persistence, and feedback restricted to closed complaints.

## Project structure

```text
Complaint-management-system/
├── complaint-backend/       # Spring Boot REST API and MongoDB persistence
├── complaint-frontend/      # React application built with Vite
├── README.md
└── .gitignore
```

The original plain HTML/CSS/JavaScript frontend is preserved in `complaint-frontend/legacy/` as a reference. The active React app is in `complaint-frontend/src/`.

## Tech stack

- Java 17, Spring Boot, Spring Security, JWT, Spring Data MongoDB
- MongoDB
- React, Vite, Axios, JavaScript

## Roles

- **USER:** register/login, create complaints, view own complaints, and submit one feedback for a CLOSED complaint they own.
- **SUPPORT:** login, view all complaints, and update status/support notes.

## API endpoints

| Method | Endpoint | Access | Purpose |
|---|---|---|---|
| POST | `/api/auth/register` | Public | Register a USER |
| POST | `/api/auth/login` | Public | Login |
| POST | `/api/complaints` | USER | Create complaint |
| GET | `/api/complaints/my` | USER | List owned complaints |
| GET | `/api/complaints/{id}` | USER | View owned complaint |
| PUT | `/api/complaints/{id}/reopen` | USER | Reopen resolved/closed complaint |
| GET | `/api/complaints` | SUPPORT | List all complaints |
| PUT | `/api/complaints/{id}/status` | SUPPORT | Update status |
| POST | `/api/feedback/{complaintId}` | USER | Submit feedback for CLOSED owned complaint |

## Database collections

- `users`: id, name, email, passwordHash, role, timestamps
- `complaints`: id, title, description, category, userId, userEmail, status, supportNote, handledBy, timestamps, closedAt
- `feedback`: id, complaintId, userId, rating, comment, createdAt

The backend creates a unique MongoDB index on `feedback.complaintId`. Before creating it, startup checks for existing duplicate complaint IDs and fails with a reconciliation message if any are found; it never deletes or changes existing feedback. Check for duplicates before deployment:

```javascript
db.feedback.aggregate([
  { $group: { _id: "$complaintId", count: { $sum: 1 } } },
  { $match: { count: { $gt: 1 } } }
])
```

Resolve any results according to the data owner's decision, then restart the backend to create the index.

## Configuration

Set backend variables in the backend process environment or hosting platform. Spring Boot does not read `.env` files by itself.

| Variable | Required | Purpose |
|---|---|---|
| `MONGO_URI` | For Atlas/production | MongoDB connection URI. Defaults to local `mongodb://localhost:27017/complaint_management` for development. Do not commit Atlas credentials. |
| `JWT_SECRET` | Yes | Base64-encoded key that decodes to at least 32 bytes. Keep it outside source control. |
| `JWT_EXPIRATION_MS` | No | JWT lifetime; defaults to 24 hours. |
| `CORS_ALLOWED_ORIGIN_PATTERNS` | For deployed frontend | Comma-separated allowed frontend origins/patterns. Defaults to `http://localhost:5173`. |
| `SUPPORT_EMAIL`, `SUPPORT_PASSWORD` | Optional | If both are set, bootstrap a SUPPORT account at startup. |
| `PORT` | No | Backend HTTP port; defaults to `8080`. |

The frontend reads `VITE_API_BASE_URL` at build time. Leave it empty for local development to use the Vite `/api` proxy; set it to the backend origin when deploying the frontend separately. Vite reads local `.env.local` files; do not commit them. `.env.example` contains no credentials.

## Run locally

Prerequisites: Java 17, MongoDB, and Node.js/npm.

1. Configure the backend environment (`MONGO_URI`, `JWT_SECRET`, and optionally `SUPPORT_EMAIL`/`SUPPORT_PASSWORD`). `JWT_SECRET` must be a Base64-encoded key that decodes to at least 32 bytes; generate a unique value outside the repository and keep it out of source control. For Atlas, set `MONGO_URI` to the Atlas URI in the backend process environment.
2. Start the backend from `complaint-backend/`:
   - Windows: `mvnw.cmd spring-boot:run`
   - macOS/Linux: `./mvnw spring-boot:run`
3. In a separate terminal, from `complaint-frontend/`, install dependencies and start Vite:
   - `npm install` (installs Axios and the frontend dependencies)
   - `npm run dev`
4. Open the Vite URL (usually `http://localhost:5173`). Vite proxies `/api` requests to `http://localhost:8080`.

For a separately hosted frontend, set `VITE_API_BASE_URL` to the backend origin at build time and configure backend `CORS_ALLOWED_ORIGIN_PATTERNS` to include the frontend origin. See `complaint-frontend/.env.example`.

The backend also exposes `PUT /api/complaints/{id}/reopen` for the owning USER, but reopening is not part of the FSD-15 requirements. The endpoint only allows complaints in `RESOLVED` or `CLOSED` status to be reopened; the frontend intentionally has no reopen button.

**Complaint Management System – Live Deployment**

**Frontend:** https://complaint-management-system-pearl.vercel.app/

**Backend API:** https://complaint-management-system-yh8c.onrender.com

**Swagger API Documentation:** https://complaint-management-system-yh8c.onrender.com/swagger-ui/index.html

**Technologies:** React, Vite, Spring Boot, Java, MongoDB Atlas, JWT Authentication, Vercel and Render.

## Build

- Backend: `cd complaint-backend` then `mvnw.cmd test` (Windows) or `./mvnw test` (macOS/Linux).
- Frontend: `cd complaint-frontend` then `npm run build`.

## Deployment

Deploy the backend and frontend independently. Configure `MONGO_URI`, `JWT_SECRET`, `PORT`, `CORS_ALLOWED_ORIGIN_PATTERNS`, and optional support-account variables on the backend. Set `VITE_API_BASE_URL` at frontend build time. Existing Atlas data must pass the duplicate-feedback check before the unique index can be created.
