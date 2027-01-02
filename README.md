# SmartSlot — Real-Time Local Appointment Booking Platform

Full-stack, modular-monolithic appointment booking platform built with **Spring Boot 3.4**, **Java 21**, **PostgreSQL 16 (PostGIS + pgvector)**, **Flyway (`V1`–`V20`)**, **Apache Kafka (KRaft)**, **Spring AI 1.1 (Gemini RAG, Assistant & Verification)**, **Redis 7**, **MinIO / S3**, **React 18 + Vite + Tailwind CSS**, **Redux Toolkit**, and **Docker + Nginx**.

## Why I Built SmartSlot (The Problem)

Most people have a favourite local salon they trust — especially for monthly haircuts or right before festivals. Even when the shop is crowded, people don't want to switch to a random place; they stay and wait for hours just to get the haircut they want from the stylist they trust.

I faced this exact problem for a long time. Every time I visited my favourite salon, it took **2 to 3 hours** just waiting in line for my turn.

That frustration sparked the idea behind **SmartSlot**:
- **Book your slot from home or anywhere** — pick your favourite shop, choose your service(s) and preferred staff member, and reserve a real-time slot.
- **Skip the waiting room** — arrive just **10 minutes before your slot**, get your service done on time, and head back with hours of your day saved.
- **Built for more than salons** — although the idea started with salons, SmartSlot works for **any local service business** where customers normally lose time waiting in queues (barbershops, spas, clinics, gyms, studios, and more).

> *"Don't spend 2–3 hours waiting for your turn at a shop you love. Book your slot, walk in 10 minutes early, and walk out on time."*

## Key Features

### Customers
- **Geo-Radius Discovery & Maps:** PostGIS `ST_DWithin` / `ST_Distance` nearby search with **Near Me** / **All Shops** (`anyDistance`) toggle, Leaflet interactive maps, route directions, and category/rating/price filters.
- **Multi-Service & Dynamic Slot Booking:** Book one or multiple services in a single appointment with a DST-safe dynamic slot engine and automatic or staff-specific assignment.
- **Concurrency Safety:** Pessimistic locking + PostgreSQL `EXCLUDE USING gist` constraint prevents double-booking the same employee while allowing parallel bookings across different free employees.
- **QR Self Check-In:** Scan a shop's permanent QR code (`/check-in/:token`) to confirm arrival and instantly notify the owner and staff queue.
- **Digital Receipts & Payments:** View itemized receipts, download A4 PDF invoices (pure Java PDF 1.4), and open shareable receipt links (`/receipt/:shareToken`).
- **Favourites, Reviews, Complaints & Reminders:** Save favourite shops, leave reviews on completed visits, report issues, and receive day-of + 30-minute-before appointment reminders.

### Shop Owners
- **Multi-Shop Portal:** Manage multiple independent shops, services, staff, working hours, breaks, holidays, blocked times, images (MinIO / S3 or local), and reviews.
- **QR Check-In Management (Post-Approval):** Each shop receives its permanent check-in QR code **only after admin approval** (`checkInToken` is withheld on the backend until `APPROVED`). Owners can view, download, print (XSS-safe DOM popup), and customize the public URL (e.g., Cloudflare Tunnel).
- **Employee Staff Links & OTP:** Generate a unique portal link & QR code per staff member so employees can access *only* their assigned customer queue without a password (6-digit OTP emailed to both employee and shop owner).
- **Receipts & Payments Dashboard (`/owner/receipts`):** Track `Total Billed`, `Collected`, `Pending Balance`, and `Awaiting Bill` with date-range filters (`Today`, `This Week`, `This Month`, or custom `From` / `To` dates); apply flat or percentage discounts and add-on charges; record full or partial payments (`Cash`, `UPI`, `Card`, `Other`); view payment history; download PDFs; copy share links; and send notifications.
- **Walk-Ins & Real-Time SSE Alerts:** Create walk-in bookings and receive live Server-Sent Events (SSE) notifications with auto-refreshing queues.

### Employees (Passwordless Staff Portal — `/staff/:token`)
- **Dual-Recipient OTP Login:** 6-digit OTP valid for 10 minutes emailed to both the employee's email (if configured) and the shop owner's email; issues a 12-hour scoped `HttpOnly` session cookie.
- **Strict Queue Isolation:** Employees see only their own upcoming customers (checked-in highlighted first) and past completed/cancelled visits.
- **Dual Completion Options:**
  - **Complete & Generate Bill** — completes the visit (even before the scheduled start time if the customer arrived early) and immediately generates/issues the PDF receipt.
  - **Complete & Send to Owner** — completes the visit and creates an auto-populated `PENDING_BILL` draft for the shop owner to finalize.
- **No-Show / Cancel:** Frees the slot immediately, notifies customer & owner, and advances to the next customer. *(Floating AI chatbot is hidden on `/staff/*`.)*

### Admins (Admin Console — `/admin`)
- **AI Admin Assistant (`/admin/assistant`):** Ask natural-language questions (e.g., *"Which shops received the most bookings this month?"*, *"Show shops with declining ratings"*, *"How many bookings were cancelled this week?"*, *"Which service category generates the most revenue?"*). Retrieves authorized live PostgreSQL aggregates inside a read-only transaction, auto-detects date ranges, and renders **KPI pills, AI/live summaries, and interactive bar/comparison/stacked-bar charts** with clickable shop links.
- **AI-Powered Admin Dashboard:** Toggleable via **Admin → Settings** (`V13`). Includes date range filters (`TODAY`, `WEEK`, `MONTH`), Health Score, Executive AI Briefing, inline Ask AI Analyst with charts, KPI cards, stacked charts, Top Categories/Shops, and Priority Queue.
- **AI Shop Verification Assistant (`/admin/shops/:id`):** Automatically checks submitted shop info for missing fields, flags inconsistent business details, and summarizes the application for admins while keeping final approval strictly human-controlled (`POST /api/admin/shops/{id}/ai-verify`).
- **Shop Moderation & Detail Inspection:** Searchable approval queues (`PENDING`, `APPROVED`, `REJECTED`), full shop verification page, user blocking/unblocking, category CRUD, audit logs (`V19`), and complaint handling.
- **Appointment Completion & Billing (`/admin/appointments`):** Mark appointments **Complete** (including before start time) or **Complete & Bill** directly, view/download receipts, record follow-up payments, and share receipts with customers.

### Security, Real-Time & AI
- **HttpOnly Cookie Auth + Instant Session Revocation (`V14`):** Access & rotated refresh tokens stored in `HttpOnly` cookies (secure-by-default `cookie-secure: true` in prod, `false` in dev/test). Every access JWT requires its session ID (`sid`) and is verified against active `refresh_tokens`, so single-device **Revoke** and **Sign Out of All Devices** take effect immediately and close SSE streams.
- **Email Verification & Forgot-Password OTP (`V20`):** New signups verify email via a hashed 6-digit OTP (existing/seeded accounts default to verified so nobody gets locked out). Forgot-password supports **both** email reset links and 6-digit OTPs. A double-guarded `DevOtpHelper` shows an on-screen `devOtp` preview banner **only in `dev` (incl. Cloudflare tunnel) and `test` profiles** — strictly suppressed in production.
- **Rate Limiting & Shared Redis Counters:** Fixed-window `RateLimitFilter` backed by `RateLimitStore` (`memory` or shared `redis` via atomic Lua script with fail-open fallback), plus 60s DB-backed OTP resend cooldowns and daily per-user / per-admin AI quotas.
- **Defense-in-Depth Hardening:** `OriginCsrfGuardFilter` for cookie auth, magic-byte image validation (`ImageUploadValidator`) with `nosniff` + `sandbox` CSP headers on `/api/files/**`, masked PII on public shared receipts, strict CORS (wildcards stripped outside `dev`/`test`), Swagger disabled by default in prod, XSS-safe QR print popup, `audit_logs` (`V19`), scheduled `SecurityRetentionCleanupJob`, and CI workflow (`.github/workflows/security-checks.yml`).
- **Authenticated RAG Help Chatbot with Memory (`V18`):** Spring AI + Gemini + `pgvector` embeddings indexed from `USER_HELP_GUIDE.md` with persistent per-user PostgreSQL conversation memory (`chat_memory_messages`), SSE word-by-word streaming, `<<<USER_QUESTION>>>` prompt-injection framing, and daily per-user AI caps.
- **Dark Mode & Responsive Layout:** Full light/dark theme support verified across mobile (`375×812`), tablet (`768×1024`), and desktop (`1280×800`).

---

## Project Layout

```text
smartslot/
├── docker-compose.yml              # Postgres 16 (PostGIS + pgvector), Redis 7, Kafka (KRaft), MailHog, MinIO + full profile
├── .env.example                    # Backend/infra environment variable template
├── backend/                        # Spring Boot 3.4 REST API (Maven, Java 21, no Lombok)
│   └── src/main/
│       ├── java/com/smartslot/
│       │   ├── config/             # AppProperties, AsyncConfig, AdminSeeder, OpenApiConfig
│       │   ├── common/             # BaseEntity, PageResponse, TokenHashUtil, DevOtpHelper
│       │   ├── exception/          # ApiError, domain exceptions, GlobalExceptionHandler
│       │   ├── security/           # SecurityConfig, JwtService, RateLimitFilter (Redis/Memory), OriginCsrfGuardFilter, AuditLogService, RetentionJob
│       │   ├── auth/               # Cookie auth, refresh rotation, active sessions, email OTP & password reset OTP/link
│       │   ├── user/               # Role, User entity, /api/users/me
│       │   ├── category/           # Public list & admin CRUD
│       │   ├── storage/            # Local & S3/MinIO image storage (/api/files/**)
│       │   ├── shop/               # Multi-shop CRUD, images, PostGIS discovery
│       │   ├── service/            # Service catalog CRUD
│       │   ├── employee/           # Staff CRUD, service mapping, portal_token regeneration
│       │   ├── availability/       # Hours/breaks/holidays/blocks & DST-safe SlotGeneratorService
│       │   ├── appointment/        # Multi-service online & walk-in booking, locks, cancel/reschedule
│       │   ├── checkin/            # Permanent shop QR self check-in
│       │   ├── staffportal/        # Passwordless OTP employee queue & dual completion endpoints
│       │   ├── receipt/            # Digital receipts, discounts, charges, payments, PDF 1.4 generator
│       │   ├── review/             # Reviews + owner replies + rating aggregation trigger
│       │   ├── complaint/          # Customer reports & admin resolution
│       │   ├── favourite/          # Customer favourite shops
│       │   ├── notification/       # In-app feed, SSE streaming, reminders, Kafka (Email/SMS/Push + DLQ) & direct fallback
│       │   ├── chatbot/            # Spring AI + Gemini + pgvector RAG assistant + Postgres chat memory
│       │   └── admin/              # AI Admin Assistant, AI dashboard/settings, AI shop verification, approvals, billing
│       └── resources/
│           ├── application*.yml
│           └── db/migration/       # Flyway V1–V20 SQL migrations
├── frontend/                       # React 18 + Vite + Tailwind CSS + Redux Toolkit + Leaflet
│   ├── .env.example                # Frontend env template (VITE_PUBLIC_APP_URL, etc.)
│   ├── nginx.conf                  # Production reverse proxy, caching & SPA fallback
│   └── src/                        # api/, components/, features/, pages/, routes/, utils/
└── docs (*.md)
    ├── README.md
    ├── USER_HELP_GUIDE.md          # End-user guide (also indexed by the Spring AI RAG chatbot)
    ├── DEVELOPER_GUIDE.md          # Codebase walkthrough & module map
    ├── ARCHITECTURE_AND_INTERVIEW_GUIDE.md
    ├── AI_ADMIN_DASHBOARD_GUIDE.md
    └── AI_CHATBOT_GUIDE.md         # RAG chatbot code walkthrough (Spring AI + Gemini + pgvector)
```

---

## Quick Start

### 1. Configure Environment & Start Infrastructure
```powershell
copy .env.example .env
copy frontend\.env.example frontend\.env
docker compose up -d postgres redis kafka mailhog minio
```
Make sure `GEMINI_API_KEY` is set in `.env` (required by Spring AI Gemini auto-configuration when starting the backend).

| Service | Local URL | Notes |
|---|---|---|
| PostgreSQL 16 (PostGIS + pgvector) | `localhost:5432` | DB `smartslot` |
| Redis 7 | `localhost:6379` | Shared rate-limit & AI quota counters (`RATE_LIMIT_STORE=redis`) |
| Apache Kafka (KRaft) | `localhost:9092` | Async notifications (`KAFKA_ENABLED=true`): `smartslot.notifications` & `.dlq` |
| MailHog Web UI | `http://localhost:8025` | Captures booking, OTP, receipt & reminder emails in dev |
| MinIO Console | `http://localhost:9001` | Object storage for shop images |

### 2. Run Backend & Tests (JDK 21 + Maven)
```powershell
cd backend
mvn test
mvn spring-boot:run
```
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Health Check: `http://localhost:8080/actuator/health`

To run the live PostGIS & concurrency integration test:
```powershell
$env:RUN_PG_IT="true"
mvn test
```

### 3. Run Frontend (Vite)
```powershell
cd frontend
npm install
npm run dev
```
- Frontend (Dev): `http://localhost:5173`
- For phone QR/link testing via Cloudflare Quick Tunnel, set `VITE_PUBLIC_APP_URL` in `frontend/.env` and allow `https://*.trycloudflare.com` in `CORS_ALLOWED_ORIGINS` (already allowed by `vite.config.js` `allowedHosts`).

### 4. Or Run Everything in Docker (with Nginx)
```powershell
docker compose --profile full up -d --build
```
- Frontend (Docker / Nginx): `http://localhost:3000`

---

## Core API Overview

| Group | Base Path | Access | Key Operations |
|---|---|---|---|
| **Auth & Sessions** | `/api/auth` | Public / Auth | Register, login, refresh, logout, logout-all, verify email OTP, resend OTP, forgot/reset password (OTP or link), list/revoke sessions |
| **Users** | `/api/users` | Authenticated | View & update profile |
| **Discovery & Categories** | `/api/shops`, `/api/categories`, `/api/files` | Public | PostGIS nearby / `anyDistance` search, shop details, slots, public reviews, stored images |
| **Appointments** | `/api/appointments`, `/api/owner/appointments` | `CUSTOMER` / `SHOP_OWNER` | Multi-service online booking, walk-ins, cancel, reschedule, status transitions (`COMPLETED` allowed before start time) |
| **Favourites, Reviews & Complaints** | `/api/customer/favourites`, `/api/reviews`, `/api/complaints` | `CUSTOMER` / `SHOP_OWNER` | Save shops, submit/reply reviews, report issues |
| **QR Check-In** | `/api/check-in/{token}` | Public / `CUSTOMER` | Shop preview, list eligible bookings, confirm check-in |
| **Staff Portal (OTP)** | `/api/staff/{token}` | Scoped Staff Cookie | Portal info, dual-recipient OTP send/verify, isolated queue, complete/forward, complete & bill, receipt PDF |
| **Digital Receipts** | `/api/owner/receipts`, `/api/customer/receipts`, `/api/receipts/public/{shareToken}` | Role-scoped / Share Token | Issue bill, discounts & add-ons, partial/full payment history, share, public view & PDF download |
| **Notifications & SSE** | `/api/notifications` | Authenticated | Live SSE stream (20s keepalive), list, unread count, mark read |
| **AI Help Chatbot** | `/api/chat` | Authenticated (`status` public) | RAG Q&A and SSE streaming over `USER_HELP_GUIDE.md` |
| **Admin Console** | `/api/admin` | `ADMIN` | AI Admin Assistant (`/assistant/ask`), AI dashboard insights/brief/ask, AI shop verification (`/shops/{id}/ai-verify`), settings toggle, approvals, users, complaints, categories, complete & bill |

---

## Security Notes
- Raw refresh tokens, password-reset tokens, staff OTP codes, and staff session tokens are **never** stored in PostgreSQL — only SHA-256 digests are persisted.
- `.env` and `frontend/.env` contain local secrets and **must stay ignored** in `.gitignore`.
- Dev profile seeds an admin account from `ADMIN_EMAIL` / `ADMIN_PASSWORD` (`admin@smartslot.local` / `Admin@12345` by default — override before any non-local deployment).
- Keep your GitHub repository **Private** if you do not want others to clone the source code.

---

## Database Migrations (`V1`–`V20`)
`V1` extensions & users · `V2` categories & PostGIS shops · `V3` services & employees · `V4` availability tables · `V5` appointments & overlap exclusion constraint · `V6` reviews, complaints & notifications · `V7` default categories · `V8` shop pending notification · `V9` pgvector RAG store · `V10` favourite shops · `V11` appointment reminders · `V12` multi-service appointments · `V13` platform settings · `V14` refresh token session metadata · `V15` shop QR check-in · `V16` employee portal & OTP · `V17` digital receipts & payments · `V18` persistent per-user chatbot memory · `V19` security audit logs · `V20` email verification & forgot-password OTP support.

---

## Author

Built by **Phaneendra Guduru** · [LinkedIn](https://www.linkedin.com/in/phaneendra-guduru)
