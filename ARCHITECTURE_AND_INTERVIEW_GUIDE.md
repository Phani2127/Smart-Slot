# SmartSlot — Complete Architecture, Flows & Interview Reference Guide

> **Purpose:** Single reference file capturing how every major subsystem of SmartSlot works—covering code flows, design reasons, interview answers, credentials, and Docker/Nginx deployment.  
> *(Pair with [DEVELOPER_GUIDE.md](DEVELOPER_GUIDE.md) for the module map & reading order.)*

---

## 1. Security & Authentication Flow (File-by-File)

```mermaid
sequenceDiagram
    actor User
    participant FE as React (axiosInstance.js)
    participant Filter as JwtAuthenticationFilter
    participant SecCfg as SecurityConfig
    participant Ctrl as Controller
    participant Svc as AuthService / Service
    participant DB as PostgreSQL

    User->>FE: Login (email + password)
    FE->>Ctrl: POST /api/auth/login (public)
    Ctrl->>Svc: AuthService.login()
    Svc->>DB: Verify BCrypt(12) hash & save SHA-256 RefreshToken hash
    Svc-->>FE: 200 { accessToken (15m JWT), refreshToken (7d opaque) }

    User->>FE: Call protected API
    FE->>Filter: Authorization: Bearer <JWT>
    Filter->>Filter: JwtService validates signature, issuer & expiry
    Filter->>DB: loadUserById(sub) — rejects blocked users IMMEDIATELY
    Filter->>SecCfg: Set SecurityContextHolder
    SecCfg->>Ctrl: Check role -> ALLOW (401/403 JSON on failure)
    Ctrl->>Svc: OwnershipValidator checks ownerId == principal.id
    Svc-->>FE: 200 OK
```

| File | Responsibility |
|---|---|
| `config/AppProperties.java` | Binds `app.jwt.*`, `app.cors.*`, `app.password-reset.*`, `app.admin-seed.*` from env / `.env`. |
| `config/AdminSeeder.java` | Idempotent `ApplicationRunner` seeding initial `ADMIN` from `ADMIN_EMAIL` / `ADMIN_PASSWORD`. |
| `common/util/TokenHashUtil.java` | Generates 32-byte `SecureRandom` opaque tokens and SHA-256 hashes (raw refresh/reset tokens are **never** stored in DB). |
| `user/entity/Role.java` & `User.java` | `ADMIN`, `SHOP_OWNER`, `CUSTOMER`; stores `blocked`, `active`, BCrypt `passwordHash`. |
| `security/UserPrincipal.java` | Adapts `User` → Spring `UserDetails` (`ROLE_` prefix, `isAccountNonLocked() = !blocked`, `isEnabled() = active`). |
| `security/CustomUserDetailsService.java` | `loadUserByUsername(email)` for login; `loadUserById(UUID)` on every JWT request. |
| `security/JwtService.java` | JJWT `0.12.6` signing (`jti`, `iss`, `sub`, `email`, `role`, `iat`, `exp`) & validation with injected `Clock`. Supports Base64 or plain UTF-8 secrets ≥ 32 bytes. |
| `security/JwtAuthenticationFilter.java` | `OncePerRequestFilter` — extracts Bearer JWT, validates, **reloads user from PostgreSQL** so blocked users lose access immediately. |
| `security/RestAuthenticationEntryPoint.java` | Returns JSON `401 Unauthorized` (`ApiError`). |
| `security/RestAccessDeniedHandler.java` | Returns JSON `403 Forbidden` (`ApiError`). |
| `security/OwnershipValidator.java` | Horizontal privilege guard: `requireOwnerOrAdmin(actor, resourceOwnerId, label)`. |
| `security/SecurityConfig.java` | Stateless REST, CSRF disabled, CORS, BCrypt(12), route role matrix, filter ordering. |
| `auth/entity/RefreshToken.java` | Persisted SHA-256 hash, `expiresAt` (+7d), `revokedAt`. Supports `revokeAllActiveByUserId`. |
| `auth/entity/PasswordResetToken.java` | Single-use SHA-256 hash, `expiresAt` (+30m), `usedAt`. |
| `auth/service/AuthService.java` | `register` (blocks `ADMIN` self-register), `login`, `refresh` (rotation!), `logout`, `logoutAll`, `forgotPassword` (always 200 to prevent enumeration), `resetPassword` (revokes all sessions). |
| `frontend/src/api/axiosInstance.js` | Attaches JWT; on `401`, queues concurrent requests, refreshes once, replays requests, or logs out. |

---

## 2. Why Both Flyway Migrations & JPA Entities Exist

| Layer | Talks To | Purpose | Example |
|---|---|---|---|
| **Flyway (`.sql`)** | PostgreSQL | Creates/versions real tables, indexes, constraints, triggers | `V5__appointments_and_exclusion_constraint.sql` |
| **JPA Entity (`.java`)** | Java / Hibernate | Maps rows into Java objects for repositories & services | `Appointment.java` |
| **DTO (`record`)** | REST API / Frontend | Controls input/output shape (hides `passwordHash`) | `UserResponse.java` |

**Why not only `ddl-auto: update` (no Flyway)?**
1. Hibernate **cannot** create PostGIS `GEOGRAPHY(POINT, 4326)`, `EXCLUDE USING gist`, generated `tstzrange` columns, partial unique indexes, or triggers (`trg_shops_sync_location`, `trg_reviews_recompute_rating`).
2. `ddl-auto: update` has no version history and cannot safely evolve production schemas.

**How they stay in sync:** `spring.jpa.hibernate.ddl-auto: validate` — Flyway migrates first, then Hibernate verifies every `@Entity` against real PostgreSQL tables and fails fast on mismatch.

**Rule when changing schema:** Add a **new** `V8__*.sql` (never edit applied `V1`–`V7`), update the `@Entity`, then update DTOs if exposed.

---

## 3. PostGIS Location Search & Customer Privacy

### Database (`V2__categories_and_shops_postgis.sql`)
- `latitude NUMERIC(9,6)`, `longitude NUMERIC(9,6)`, `location GEOGRAPHY(POINT, 4326)`.
- `GEOGRAPHY` measures spherical Earth distance in **meters** (not flat degrees).
- Trigger `trg_shops_sync_location` auto-builds `location` via `ST_SetSRID(ST_MakePoint(NEW.longitude, NEW.latitude), 4326)::geography` so JPA only maps simple `BigDecimal` fields.
- Spatial index: `idx_shops_location_gist` (`USING GIST (location)`).

### Backend (`ShopRepository.java` & `ShopService.java`)
- Native SQL uses `ST_DWithin` (uses GiST index to filter within `radiusMeters`) and `ST_Distance` (exact meters for sorting).
- **Important:** `ST_MakePoint(:lng, :lat)` takes **longitude first**.
- Strictly filters `approval_status = 'APPROVED' AND is_active = TRUE`.
- Clamps `radiusMeters` to `[100 m, 50 km]` (default `1000 m`), caps page size to `50`.
- Text fallback (`searchApprovedFallback`) searches `area`, `city`, `postal_code`, shop name, and service name when GPS is denied.

### Customer Privacy
1. Customer `lat`/`lng` are **never stored** in PostgreSQL.
2. API responses return only computed `distanceMeters` (never echoing customer coordinates).
3. `useGeolocation.js` uses `enableHighAccuracy: false` (coarse location, 5-min cache).
4. Location permission is optional—denying seamlessly switches to area/city/pincode search.
5. *(Production hardening tip: redact `lat`/`lng` from reverse-proxy access logs or use `POST` body for coordinates.)*

### Route / Directions Feature (`frontend/src/utils/directions.js`)
- Free, zero-API-key Google Maps deep link: `https://www.google.com/maps/dir/?api=1&destination=<lat>,<lng>[&origin=<userLat>,<userLng>]`.
- `origin` is appended strictly client-side when granted.
- Available on Discovery cards (`ShopCard.jsx`), Map pin popups (`NearbyMapView.jsx`), and Shop Details (`ShopDetailPage.jsx`).

---

## 4. Dynamic Slot Engine & Double-Booking Prevention

### Dynamic Slot Calculation (`SlotGeneratorService.java`)
- Pure Java (zero DB dependencies) → super fast & unit-tested.
- Converts shop & employee local hours/breaks to UTC `Instant`s via `ZonedDateTime.of(date, time, zoneId).toInstant()` (**DST-safe**).
- Intersects `shopWindow ∩ empWindow`, subtracts `shopBreaks + shopBlockedTimes + employeeBreaks + employeeBlockedTimes + confirmedAppointments`.
- Half-open overlap rule `[start, end)`:
  ```java
  return this.start.isBefore(other.end) && this.end.isAfter(other.start);
  ```
  Allows **back-to-back** slots (`10:00–10:30` and `10:30–11:00`).

### 3-Layer Zero Double-Booking Defense (`AppointmentService.java`)
1. **Pessimistic row lock:** `SELECT ... FROM employees WHERE id = ? FOR UPDATE`. For "Any Available", eligible employee IDs are sorted in **ascending UUID order** before locking (**prevents deadlocks**), then the **least-booked** available employee is assigned.
2. **In-transaction re-validation:** Re-checks working hours, breaks, holidays, blocked times, and overlaps immediately before insert.
3. **PostgreSQL GiST exclusion constraint (`V5`):**
   ```sql
   EXCLUDE USING gist (employee_id WITH =, time_range WITH &&)
   WHERE (status = 'CONFIRMED')
   ```
   Even raw SQL bypassing Java raises SQLState **`23P01`**, mapped by `GlobalExceptionHandler` to **`409 Conflict`**.

### Dynamic Filtering Fix (PostgreSQL + Hibernate 6)
- Avoid `(:param IS NULL OR a.startTime >= :param)` in PostgreSQL JPQL (causes `ERROR: could not determine data type of parameter`).
- `AppointmentRepository` extends `JpaSpecificationExecutor<Appointment>` and `AppointmentService` appends Criteria `Predicate`s only for non-null filters.

---

## 5. Async Post-Commit Email Flow (MailHog / SMTP)

### How `eventPublisher.publishEvent(...)` Actually Connects to `AsyncConfig`

```text
POST /api/appointments
  └─► AppointmentService.bookOnline() [@Transactional]
        └─► NotificationService.notifyUser()
              ├── notificationRepository.save(n)
              └── eventPublisher.publishEvent(new NotificationEmailEvent(...))
                    │
                    ▼  Spring sees @TransactionalEventListener(AFTER_COMMIT)
                    │  PARKS event inside the current transaction (does NOT send yet!)
                    ▼
              PostgreSQL runs COMMIT
                ├── FAIL (e.g. 23P01) → ROLLBACK → event DISCARDED ❌ (no phantom email!)
                └── SUCCESS → Spring wakes NotificationEmailListener.onNotification()
                                └─► Hits @Async("notificationExecutor") proxy
                                └─► Submits job to ThreadPoolTaskExecutor from AsyncConfig
                                      ├── HTTP thread returns 201 Created immediately ✅
                                      └── smartslot-mail-* thread calls mailSender.send()
                                            └─► MailHog (:1025) → view at http://localhost:8025
```

- **`AsyncConfig.java` does NOT listen for events.** It creates the thread pool bean named `"notificationExecutor"` (`core=2`, `max=8`, `queue=200`, prefix `smartslot-mail-`).
- **`@Async("notificationExecutor")`** on `NotificationEmailListener.onNotification(...)` matches that bean by exact name.
- **Dev:** MailHog (`mailhog/mailhog:v1.0.1`) — 100% free & open-source local SMTP catcher.
- **Production:** Zero Java changes—just swap `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH=true`, `MAIL_SMTP_STARTTLS=true` in `.env` (Brevo, Resend, SES, SendGrid, etc.).
- **Interview Upgrade Path:** Mention the **Transactional Outbox pattern** for guaranteed retries if the JVM crashes after commit.

---

## 6. MinIO / S3 Object Storage Flow

### Why Proxy Through Spring Boot?
- MinIO credentials stay server-side (bucket stays private).
- Enforces ownership check (`OwnershipValidator`), file type (`JPEG/PNG/WebP`), and max size (`5 MB`).
- Swapping MinIO ↔ AWS S3 ↔ local disk is just changing `STORAGE_PROVIDER=s3|local` in `.env`.

### Flows
- **Upload:** React `FormData` (`ownerApi.js`) → `POST /api/owner/shops/{id}/images` → `ShopService` validates ownership → `S3StorageService` stores under `shops/<shopId>/<uuid>.ext` in bucket `smartslot-images` → saves **metadata only** in PostgreSQL `shop_images`.
- **Display:** `<img src="/api/files/shops/{id}/{uuid}.jpg" />` → `FileController` (public GET) → `S3StorageService.loadAsResource()` fetches bytes via **`s3Client.getObjectAsBytes(...)`** and returns a **`ByteArrayResource`** (fixes the `InputStreamResource` double-read `500` error and closes connections immediately!) with `Cache-Control: public, max-age=604800`.
- **Delete:** `DELETE /api/owner/shops/{id}/images/{imageId}` → ownership check → deletes object from MinIO + deletes `shop_images` row.

### Important Setup Notes
- Uses community drop-in image **`pgsty/minio:latest`** in `docker-compose.yml` (official `minio/minio` and `quay.io/minio/minio` now return `401 Unauthorized`).
- `application.yml` imports root `.env` automatically via `spring.config.import: optional:file:../.env[.properties]` (`application-test.yml` pins `provider: local`).
- Known tiny TODO: `ownerApi.js` sends query param `isPrimary`, while `OwnerShopController.java` expects `primary` (first upload still auto-becomes primary).

---

## 7. Nginx, Multi-Stage Dockerfiles & Docker Compose

### Local Dev vs Full Docker
| Mode | Command | Uses Nginx? | Frontend URL |
|---|---|---|---|
| **Local Dev** | `docker compose up -d` + `mvn spring-boot:run` + `npm run dev` | **No** (Vite handles static + `/api` proxy) | `http://localhost:5173` |
| **Full Docker** | `docker compose --profile full up -d --build` | **Yes** (`nginx:1.27-alpine`) | `http://localhost:3000` |

### The 3 Jobs of `frontend/nginx.conf`
1. **Reverse Proxy (`/api/` → `http://backend:8080/api/`):** Same origin (no CORS errors), forwards real IP/protocol headers, sets `client_max_body_size 10M` for image uploads.
2. **Static File Serving + Browser Cache Headers:** Serves compiled `/app/dist` with `Cache-Control: public, immutable` (30 days) for Vite's content-hashed assets.
3. **SPA Fallback (`try_files $uri $uri/ /index.html`):** Prevents `404` when refreshing React Router routes like `/owner/shops`.

### Exact 6 Steps of `docker compose --profile full up -d --build`
1. Reads `.env` and activates all 5 services (`postgres`, `mailhog`, `minio`, `backend`, `frontend`).
2. Builds `smartslot-backend` (Maven → slim JRE 21) and `smartslot-frontend` (Node build → slim Nginx).
3. Reuses existing `smartslot_pgdata` & `smartslot_minio` volumes (no data loss!).
4. Starts `backend` after `postgres` healthcheck passes; connects via Docker DNS (`postgres:5432`, `mailhog:1025`, `http://minio:9000`).
5. Starts `frontend` (Nginx) on `localhost:3000` → container port `80`.
6. Detaches (`-d`). *(Stop manual `mvn spring-boot:run` first so port `8080` is free!)*

---

## 8. Quick Reference: URLs, Credentials & Commands

### Local URLs & Credentials
| Service | URL / Host | Credentials |
|---|---|---|
| **Frontend (Vite dev)** | `http://localhost:5173` | Register at `/register` |
| **Frontend (Docker / Nginx)** | `http://localhost:3000` | Same |
| **Backend Swagger UI** | `http://localhost:8080/swagger-ui.html` | Dev Admin: `admin@smartslot.local` / `Admin@12345` |
| **Backend Health** | `http://localhost:8080/actuator/health` | — |
| **MailHog Inbox** | `http://localhost:8025` | No login |
| **MinIO Console** | `http://localhost:9001` | `smartslot_minio` / `smartslot_minio_pass` |
| **PostgreSQL (DBeaver)** | `localhost:5432` · DB `smartslot` | `smartslot_user` / `smartslot_dev_pass` |

### Handy Commands
```powershell
# Start infra only (Postgres + MailHog + MinIO)
cd d:\NestJs\smartslot
docker compose up -d

# Start EVERYTHING in Docker (includes Backend + Nginx Frontend)
docker compose --profile full up -d --build

# Stop containers (keeps DB & MinIO data — do NOT add -v unless wiping data!)
docker compose --profile full down

# Run backend unit tests
cd d:\NestJs\smartslot\backend
$env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
$mvn="$env:USERPROFILE\.m2\wrapper\dists\apache-maven-3.9.16-bin\4200fbc6\apache-maven-3.9.16\bin\mvn.cmd"
& $mvn test

# Run live PostGIS + 10-thread concurrency integration test
$env:RUN_PG_IT="true"
& $mvn test -Dtest=SmartSlotPostGisIntegrationTest

# Build frontend production bundle
cd d:\NestJs\smartslot\frontend
npm run build
```

## 9. Recent Architecture Additions (V9–V20)

| Feature | Migration | Key Design Choices |
|---|---|---|
| **Spring AI RAG Chatbot** | `V9` | `pgvector` HNSW cosine index (768-dim) over `USER_HELP_GUIDE.md`; authenticated-only `POST /api/chat` & SSE `/api/chat/stream`; role-specific starter prompts |
| **Favourites & Reminders** | `V10`, `V11` | Unique `(user_id, shop_id)` favourites; scheduled day-of & 30-min-before reminder tracking |
| **Multi-Service Booking** | `V12` | `appointment_services` snapshot table; dynamic slot engine sums selected durations and checks single employee eligible for all services |
| **AI Admin Dashboard & Toggle** | `V13` | `platform_settings` DB toggle; read-only `TransactionTemplate` in `AdminAiInsightsService` releases DB connections before Gemini calls; rule-based fallback |
| **HttpOnly Cookie Auth & Instant Revocation** | `V14` | Access JWT embeds `sid` (`refresh_tokens.id`); `JwtAuthenticationFilter` verifies session is active & unrevoked so single-device / global sign-out applies immediately + closes SSE streams |
| **Shop QR Self Check-In (Post-Approval)** | `V15` | Permanent `shops.check_in_token` (withheld as `null` until `approvalStatus == APPROVED`), `appointments.checked_in_at`, `CUSTOMER_CHECKED_IN` SSE notification |
| **Passwordless Staff Portal (OTP)** | `V16` | Unique `employees.portal_token` (hidden publicly); SHA-256 hashed 6-digit OTP with 60s resend cooldown emailed to **both** employee (if set) and shop owner; 12h scoped `HttpOnly` cookie (`Path=/api/staff`) |
| **Digital Receipts & Payments** | `V17` | `receipts`, `receipt_items`, `receipt_payments`; zero-dependency pure Java 21 PDF 1.4 generator (`ReceiptPdfGenerator`); date-range filters (`TODAY`/`WEEK`/`MONTH`/`from`–`to`) filtering both rows & KPIs; staff dual completion (`complete` drafts vs `complete-and-bill`); public `/receipt/:shareToken` with masked PII |
| **Persistent Per-User Chat Memory** | `V18` | `chat_memory_messages` via `PostgresChatMemoryRepository` (`MessageWindowChatMemory`, 16 msgs); `u:<userId>:<convId>` isolation; strips `<<<USER_QUESTION>>>` framing before save |
| **Security Audit Logs & Hardening** | `V19` | `audit_logs` table; `RateLimitFilter` + `RateLimitStore` (`memory` or Redis atomic Lua counters); `OriginCsrfGuardFilter`; magic-byte `ImageUploadValidator` + `nosniff`/`sandbox` headers; secure-by-default cookies; strict CORS; `SecurityRetentionCleanupJob` |
| **Email Verification & Forgot-Password OTP** | `V20` | `users.email_verified` (`DEFAULT TRUE` so existing accounts stay unlocked; new signups start `false`), `email_verification_otps`, and `password_reset_tokens.otp_code_hash`; `DevOtpHelper` exposes `devOtp` strictly in `dev`/`test` profiles only |
| **AI Admin Assistant & Shop Verification** | — | `AdminAssistantService` (`/admin/assistant`, intent + range detection, live SQL revenue/booking/cancellation/declining-rating charts, `150/day` quota) & `AdminShopVerificationService` (`POST /api/admin/shops/{id}/ai-verify`) |
| **Real-Time SSE Hardening** | — | Single shared SSE emitter per tab, 20s `: keepalive` heartbeat, `DispatcherType.ASYNC` permitted, `Cache-Control: no-cache, no-transform` |
| **Kafka Notification Delivery (Email / SMS / Push + DLQ)** | — | `KAFKA_ENABLED=true` routes `NotificationChannelEvent` `AFTER_COMMIT` to `smartslot.notifications` (3 partitions, keyed by `recipientUserId`); `KafkaNotificationConsumer` retries 3× (2s backoff) before routing failures to `smartslot.notifications.dlq` via dedicated non-looping `dlqKafkaListenerContainerFactory`; direct `@Async` fallback when disabled |

---

### Handy DBeaver Queries
```sql
SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;
SELECT id, email, full_name, role, is_blocked FROM users ORDER BY created_at DESC;
SELECT id, name, area, approval_status, avg_rating, review_count, ST_AsText(location) FROM shops;
SELECT booking_reference, status, booking_source, start_time, end_time, price_snapshot FROM appointments ORDER BY start_time DESC;
SELECT receipt_number, payment_status, subtotal, discount_amount, additional_charges_total, total_amount, amount_paid, balance_due FROM receipts ORDER BY created_at DESC;
```
