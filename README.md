# SmartSlot — Multi-Vendor Appointment Booking Platform

Modular monolithic appointment booking platform built with **Spring Boot 3.4**, **Java 21**, **PostgreSQL + PostGIS**, **Flyway**, **JWT Security**, and **React + Tailwind CSS**.

## Project Layout

```text
smartslot/
├── docker-compose.yml              # PostgreSQL 16 + PostGIS 3.4 + MailHog
├── .env.example                    # Environment variable template
├── backend/                        # Spring Boot 3.4 REST API (Maven, Java 21)
│   └── src/main/
│       ├── java/com/smartslot/
│       │   ├── config/             # AppProperties, OpenAPI, Clock, AdminSeeder
│       │   ├── common/             # BaseEntity, PageResponse, MessageResponse, TokenHashUtil
│       │   ├── exception/          # ApiError, domain exceptions, GlobalExceptionHandler
│       │   ├── security/           # JWT, Filter, RBAC SecurityConfig, OwnershipValidator
│       │   ├── user/               # Role, User entity, profile APIs (/api/users/me)
│       │   └── auth/               # Register, Login, Refresh, Logout, Forgot/Reset Password
│       └── resources/
│           ├── application*.yml
│           └── db/migration/       # Flyway V1–V7 PostgreSQL/PostGIS schema scripts
└── frontend/
    └── public/brand/               # Official Concept 3 SVG logo marks
```

## Quick Start

### 1. Start PostgreSQL + PostGIS & MailHog
```bash
copy .env.example .env
docker compose up -d
```
- PostgreSQL + PostGIS: `localhost:5432`
- MailHog Web UI (captures password-reset emails in dev): `http://localhost:8025`

### 2. Run Backend & Tests (JDK 21 + Maven)
```bash
cd backend
mvn test
mvn spring-boot:run
```
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Health check: `http://localhost:8080/actuator/health`

### Implemented Endpoints (Phase 1 & 2)
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/auth/register` | Public | Register `CUSTOMER` or `SHOP_OWNER` (`ADMIN` blocked) |
| `POST` | `/api/auth/login` | Public | Authenticate & receive JWT + rotated refresh token |
| `POST` | `/api/auth/refresh` | Public | Rotate refresh token & issue new token pair |
| `POST` | `/api/auth/logout` | Public | Revoke a refresh token (idempotent) |
| `POST` | `/api/auth/logout-all` | Authenticated | Revoke all active refresh tokens |
| `POST` | `/api/auth/forgot-password` | Public | Send single-use 30-min reset link (non-enumerating) |
| `POST` | `/api/auth/reset-password` | Public | Reset password & revoke all active sessions |
| `GET` | `/api/users/me` | Authenticated | Fetch current user profile |
| `PUT` | `/api/users/me` | Authenticated | Update full name & phone |

### Security Defaults (Dev Profile)
- Dev profile seeds an initial admin from `ADMIN_EMAIL` / `ADMIN_PASSWORD` (`admin@smartslot.local` / `Admin@12345` by default — override via env vars before deploying).
- Raw refresh & password-reset tokens are **never** stored in PostgreSQL; only SHA-256 digests are persisted.
- Every JWT request reloads user status so blocked/deactivated accounts lose access immediately.
