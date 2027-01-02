# SmartSlot — Developer Guide & Codebase Walkthrough

This guide explains **how SmartSlot works end-to-end**, **which files matter most**, and **where to start reading the code** in VS Code so you can confidently understand, debug, and extend the platform.

---

## 1. Big Picture: How SmartSlot Works

SmartSlot is a **modular monolith**: one Spring Boot 3.4 backend organized by business domain, paired with a React.js (Vite + Tailwind + Redux Toolkit) frontend and PostgreSQL 16 + PostGIS 3.4.

```mermaid
flowchart LR
    subgraph FE["Frontend (React + Vite :5173 / Nginx :3000)"]
        UI["Pages (Lazy-Loaded)\nCustomer / Owner / Admin"]
        STORE["Redux Toolkit Store\n(auth, shops, appointments, notifications)"]
        AX["axiosInstance.js\n(Bearer JWT + silent 401 refresh)"]
    end

    subgraph BE["Backend (Spring Boot 3.4 :8080)"]
        SEC["SecurityConfig +\nJwtAuthenticationFilter"]
        CTRL["REST Controllers\n(Validation & HTTP only)"]
        SVC["Service Layer\n(Business Logic & @Transactional)"]
        REPO["JPA Repositories\n(PostGIS SQL & Row Locks)"]
        MAIL["@Async AFTER_COMMIT\nNotificationEmailListener"]
        STOR["StorageService\n(Local FS or S3/MinIO)"]
    end

    subgraph INFRA["Infrastructure (Docker Compose)"]
        DB[("PostgreSQL 16\n+ PostGIS 3.4\n+ btree_gist")]
        MH["MailHog SMTP\n(:1025 / UI :8025)"]
        S3["MinIO / AWS S3\n(Optional :9000)"]
    end

    UI --> STORE --> AX -->|"HTTPS / JSON"| SEC --> CTRL --> SVC
    SVC --> REPO --> DB
    SVC --> STOR --> S3
    SVC -.->|"Domain Event\n(after COMMIT)"| MAIL --> MH
```

### The Complete Multi-Vendor Lifecycle

1. **Platform Seed (`ADMIN`):** On startup in `dev`, `AdminSeeder` creates `admin@smartslot.local` from environment variables.
2. **Shop Onboarding (`SHOP_OWNER` → `ADMIN`):**
   - A shop owner registers at `/register` (`role = SHOP_OWNER`) and creates one or more shops (`/owner/shops`).
   - Every new shop starts as `PENDING` and is **invisible** to customers.
   - An admin approves the shop (`/admin/shops`), flipping it to `APPROVED`. It immediately appears in customer search and PostGIS nearby discovery.
3. **Shop Setup (`SHOP_OWNER`):**
   - Adds **Services** (price, duration in minutes), **Employees**, and maps which employee performs which service.
   - Configures **Working Hours**, **Shop/Employee Breaks**, **Holidays**, and **Blocked Times**.
   - Picks exact shop coordinates using the interactive Leaflet map (`LocationPickerMap.jsx`). A PostgreSQL trigger (`trg_shops_sync_location`) automatically keeps the PostGIS `location` point in sync.
4. **Discovery & Dynamic Booking (`CUSTOMER`):**
   - Discovery asks for GPS permission. If granted, it calls `GET /api/shops/nearby` using PostGIS `ST_DWithin` / `ST_Distance` and toggles between **List** and **Leaflet Map**. If denied, it seamlessly falls back to `GET /api/shops?area=...`.
   - Selecting a service, specialist (or **Any Available**), and date calls `GET /api/shops/{id}/availability` — slots are **calculated live**, never stored in advance.
   - Booking calls `POST /api/appointments` under a PostgreSQL pessimistic lock + GiST exclusion constraint. Confirmed bookings write an audit trail, persist in-app notifications, and queue async emails after commit.
5. **Post-Booking (`SHOP_OWNER` & `CUSTOMER`):**
   - Owners manage today's queue, create **Walk-In** bookings, and mark appointments `COMPLETED`, `NO_SHOW`, or `CANCELLED`.
   - Customers can **Cancel** or **Reschedule** (respecting shop cutoffs), submit **one Review** per completed appointment (auto-updating `shops.avg_rating` via a DB trigger), or **Report a Shop** (`complaints`).

---

## 2. Where to Start Reading the Code (Recommended Order)

Don't try to read all 164 Java files at once. Follow this **5-step path**:

### Step 1 — Database Schema (The Source of Truth)
Start here to understand every table, constraint, and trigger before reading a line of Java:
1. `backend/src/main/resources/db/migration/V1__extensions_and_users.sql` — extensions, `users`, hashed tokens
2. `backend/src/main/resources/db/migration/V2__categories_and_shops_postgis.sql` — PostGIS `GEOGRAPHY(POINT, 4326)` & `trg_shops_sync_location`
3. `backend/src/main/resources/db/migration/V3__services_and_employees.sql` — composite `(id, shop_id)` tenant isolation FKs
4. `backend/src/main/resources/db/migration/V4__availability_tables.sql` — working hours, breaks, holidays, `blocked_times`
5. `backend/src/main/resources/db/migration/V5__appointments_and_exclusion_constraint.sql` — **most important table** (`time_range` generated column + `excl_employee_no_overlap` GiST constraint)
6. `backend/src/main/resources/db/migration/V6__reviews_complaints_notifications.sql` — rating aggregation trigger

### Step 2 — Security & Auth Flow
1. `backend/src/main/java/com/smartslot/security/SecurityConfig.java` — which routes are public vs role-restricted
2. `backend/src/main/java/com/smartslot/security/JwtService.java` — token signing & parsing
3. `backend/src/main/java/com/smartslot/security/JwtAuthenticationFilter.java` — **notice why blocked users lose access immediately** (reloads user from DB on each request)
4. `backend/src/main/java/com/smartslot/security/OwnershipValidator.java` — prevents Owner A from touching Owner B's shop
5. `backend/src/main/java/com/smartslot/auth/service/AuthService.java` — register, login, refresh-token rotation, password reset
6. `backend/src/main/java/com/smartslot/exception/GlobalExceptionHandler.java` — centralized JSON error mapping (including PostgreSQL `23P01` → `409 Conflict`)

### Step 3 — Core Platform Logic (The Heart of SmartSlot)
1. `backend/src/main/java/com/smartslot/shop/repository/ShopRepository.java` — exact native PostGIS `ST_DWithin` / `ST_Distance` SQL
2. `backend/src/main/java/com/smartslot/availability/service/SlotGeneratorService.java` — dynamic, DST-safe slot engine
3. `backend/src/main/java/com/smartslot/appointment/service/AppointmentService.java` — online booking, walk-ins, locking, cancel, reschedule, status transitions
4. `backend/src/main/java/com/smartslot/notification/service/NotificationService.java` & `NotificationEmailListener.java` — in-app + post-commit async email

### Step 4 — Read the Tests (Best Documentation of Edge Cases)
1. `backend/src/test/java/com/smartslot/availability/service/SlotGeneratorServiceTest.java`
2. `backend/src/test/java/com/smartslot/appointment/service/AppointmentServiceTest.java`
3. `backend/src/test/java/com/smartslot/security/AuthSecurityMockMvcTest.java`
4. `backend/src/test/java/com/smartslot/integration/SmartSlotPostGisIntegrationTest.java` — live PostGIS + **10-thread double-booking race** + raw SQL `23P01` test

### Step 5 — Frontend Wiring
1. `frontend/src/api/axiosInstance.js` — attaches JWT & silently refreshes expired tokens while queuing concurrent requests
2. `frontend/src/routes/AppRoutes.jsx` & `ProtectedRoute.jsx` — lazy-loaded routes & role guards
3. `frontend/src/app/store.js` & `frontend/src/features/` — Redux Toolkit slices
4. `frontend/src/pages/customer/DiscoveryPage.jsx` + `frontend/src/components/shop/NearbyMapView.jsx`
5. `frontend/src/pages/customer/ShopDetailPage.jsx` — full booking UX
6. `frontend/src/pages/owner/OwnerShopsPage.jsx` + `frontend/src/components/forms/LocationPickerMap.jsx`

---

## 3. Deep Dive: The 5 Most Important Mechanisms

### A. Zero Double-Booking (3-Layer Defense)
Two customers clicking the exact same slot at the same millisecond **cannot** both succeed:
1. **Pessimistic Row Lock (`EmployeeRepository.findByIdAndShopIdForUpdate`):** `SELECT ... FOR UPDATE` on the `employees` row serializes concurrent bookings for that specialist (and avoids deadlocks in "Any Available" mode by locking in ascending UUID order).
2. **Re-validation Inside `@Transactional`:** Immediately before inserting, `AppointmentService` re-checks working hours, breaks, holidays, blocked times, and existing `CONFIRMED` overlaps.
3. **PostgreSQL GiST Exclusion Constraint (`V5`):**
   ```sql
   EXCLUDE USING gist (employee_id WITH =, time_range WITH &&)
   WHERE (status = 'CONFIRMED')
   ```
   Using a half-open range `[start, end)` allows **back-to-back** appointments (`10:00–10:30` and `10:30–11:00`) while blocking **any** overlap even if raw SQL bypassed Java entirely. SQLState `23P01` is translated to HTTP `409 Conflict`.

### B. Dynamic Slot Generation (No Stored Slots)
`SlotGeneratorService` computes available slots on the fly for `(shop, service, date, optional employeeId)`:
- Converts shop working hours and employee working hours to UTC `Instant`s using `ZoneId.of(shop.timezone)` (handles DST cleanly).
- Subtracts merged **unavailable intervals**: shop breaks + employee breaks + `blocked_times` + existing `CONFIRMED` appointments.
- Slices remaining free intervals on `slotIntervalMinutes`, filtering out slots shorter than `service.durationMinutes` or earlier than `now + minBookingLeadMinutes`.

### C. PostGIS Location Search + Privacy
- Shops store `latitude`/`longitude` (exposed in DTOs) and `location GEOGRAPHY(POINT, 4326)` (auto-synced by DB trigger, indexed with `GiST`).
- Customer coordinates are passed strictly as ephemeral query parameters to `ST_DWithin` / `ST_Distance` — **never persisted or returned**.
- If GPS permission is denied, `DiscoveryPage.jsx` automatically switches to `GET /api/shops?area=...`.

### D. Token Security & Session Revocation
- **Access tokens (JWT):** Short-lived (15 min default).
- **Refresh & Password-Reset tokens:** Cryptographically random opaque strings; **only SHA-256 hashes** are stored in PostgreSQL (`TokenHashUtil.java`).
- Rotating a refresh token revokes the old one immediately. Resetting a password revokes **all** active sessions for that user.

### E. Post-Commit Async Emails & Swappable Storage
- `NotificationService.notifyUser(...)` saves the in-app notification row and publishes a `NotificationEmailEvent`.
- `NotificationEmailListener` uses `@Async("notificationExecutor")` + `@TransactionalEventListener(phase = AFTER_COMMIT)` so emails only go out **after** PostgreSQL commits and never slow down API responses.
- `StorageService` switches cleanly via `STORAGE_PROVIDER=local` (`LocalStorageService`) or `STORAGE_PROVIDER=s3` (`S3StorageService`, works with MinIO or AWS S3).

---

## 4. Module Reference Map

### Backend (`backend/src/main/java/com/smartslot/`)
| Package | Responsibility | Key Files |
|---|---|---|
| `config` | Typed properties, Swagger, async pool, UTC clock, admin seed | `AppProperties`, `AsyncConfig`, `AdminSeeder`, `OpenApiConfig` |
| `common` | Base UUID entity, pagination/message DTOs, token hashing | `BaseEntity`, `PageResponse`, `TokenHashUtil` |
| `exception` | Domain exceptions & JSON error mapping | `ApiError`, `GlobalExceptionHandler` |
| `security` | JWT filter, CORS, BCrypt(12), RBAC, ownership checks | `SecurityConfig`, `JwtService`, `OwnershipValidator` |
| `auth` | Register, login, refresh rotation, logout, reset password | `AuthController`, `AuthService`, `PasswordResetEmailService` |
| `user` | `Role` enum, `User` entity, `/api/users/me` | `UserController`, `UserService` |
| `category` | Public category list & admin CRUD | `CategoryController`, `CategoryService` |
| `storage` | Image upload validation & serving (`/api/files/**`) | `StorageService`, `LocalStorageService`, `S3StorageService` |
| `shop` | Multi-shop CRUD, images, PostGIS discovery | `ShopService`, `ShopRepository`, `PublicShopController`, `OwnerShopController` |
| `service` | Service catalog CRUD (price, duration, active flag) | `ShopServiceEntity`, `ShopServiceManager`, `OwnerServiceController` |
| `employee` | Staff CRUD, service assignment, pessimistic locks | `EmployeeService`, `EmployeeRepository`, `OwnerEmployeeController` |
| `availability` | Hours/breaks/holidays/blocks & dynamic slot generator | `SlotGeneratorService`, `AvailabilityConfigService` |
| `appointment` | Online/walk-in booking, cancel, reschedule, audit log | `AppointmentService`, `CustomerAppointmentController`, `OwnerAppointmentController` |
| `review` | 1 review per completed booking + owner reply | `ReviewService`, `PublicReviewController`, `CustomerReviewController` |
| `complaint` | Customer reports & admin resolution | `ComplaintService`, `CustomerComplaintController` |
| `notification` | In-app feed, SSE streaming, reminders & post-commit email | `NotificationService`, `NotificationSseService`, `NotificationEmailListener`, `AppointmentReminderService` |
| `favourite` | Customer favourite shops CRUD | `FavouriteShopController`, `FavouriteShopService` |
| `checkin` | Permanent shop QR self check-in | `CheckInController`, `CheckInService` |
| `staffportal` | Passwordless OTP employee queue & dual completion | `StaffPortalController`, `StaffPortalService`, `StaffOtpEmailService` |
| `receipt` | Digital receipts, discounts, charges, payments & PDF 1.4 | `OwnerReceiptController`, `CustomerReceiptController`, `PublicReceiptController`, `ReceiptService`, `ReceiptPdfGenerator` |
| `chatbot` | Spring AI + Gemini + pgvector RAG help assistant | `ChatbotController`, `ChatbotService`, `DocumentIndexer` |
| `admin` | AI dashboard insights/brief/ask, settings, approvals, admin billing | `AdminController`, `AdminBillingController`, `AdminAiInsightsService`, `AdminSettingsService`, `AdminService` |

### Frontend (`frontend/src/`)
| Folder | Responsibility |
|---|---|
| `app/` | Redux Toolkit store (`store.js`) |
| `api/` | Axios client (`axiosInstance.js`), `apiHelper.js` + one module per backend resource (`receiptApi`, `staffPortalApi`, `checkInApi`, etc.) |
| `features/` | Redux slices (`auth`, `shops`, `appointments`, `notifications`, `favourites`) |
| `components/` | Reusable UI (`common/` incl. `ChatWidget`, `ThemeContext`), RHF inputs (`forms/`), layouts (`layout/` incl. `NotificationBell`), `shop/` (`NearbyMapView`, `ShopQrModal`, `StaffPortalLinkModal`), `receipt/` (`BillGeneratorModal`, `ReceiptViewModal`), `appointment/` modals |
| `pages/` | Lazy-loaded pages grouped by role: `auth/`, `customer/` (incl. `CheckInPage`), `owner/` (incl. `OwnerReceiptsPage`), `staff/` (`StaffPortalPage`), `admin/` (incl. `AdminSettingsPage`, `AdminShopDetailPage`), `common/` (`HelpGuidePage`, `PublicReceiptPage`) |
| `routes/` | `AppRoutes.jsx` & `ProtectedRoute.jsx` |
| `hooks/` & `utils/` | `useGeolocation`, `useDebounce`, currency/date/status/error helpers |

---

## 5. Trace a Real Request: Clicking "Confirm Appointment"

1. **`ShopDetailPage.jsx`** sends `POST /api/appointments` via `appointmentApi.js`.
2. **`axiosInstance.js`** sends credentials (`withCredentials: true`) so the browser automatically attaches the `HttpOnly` access cookie (if expired, silently calls `/api/auth/refresh` and retries).
3. **`JwtAuthenticationFilter`** validates the cookie JWT signature, expiry, and active session ID (`sid` in `refresh_tokens`), reloads the `User` row from PostgreSQL, and populates `SecurityContext`.
4. **`SecurityConfig`** verifies role `CUSTOMER`.
5. **`CustomerAppointmentController`** validates request fields via Bean Validation (`@Valid`) and delegates to `AppointmentService.bookOnline(...)`.
6. **`AppointmentService`** runs inside `@Transactional`:
   - Locks the target `Employee` row (`FOR UPDATE`).
   - Re-checks schedule rules & overlaps.
   - Saves `Appointment` (PostgreSQL verifies `excl_employee_no_overlap`).
   - Saves `AppointmentStatusHistory` & `Notification` rows.
   - Publishes `NotificationEmailEvent`.
7. **On COMMIT:** `NotificationEmailListener` sends emails on a background `smartslot-mail-*` thread to MailHog (`http://localhost:8025`).
8. **Response (`201 Created`):** Frontend shows confirmation with `bookingReference` (e.g. `SS-LZ7UCU4C`) and refreshes bookings & notification badge.

---

## 6. "Where Do I Edit If I Want To Change...?"

| Goal | File(s) to Open |
|---|---|
| Add/change a DB column or index | Add a **new** Flyway file `V18__*.sql` in `backend/src/main/resources/db/migration/` (never edit applied V1–V17!) + update matching JPA entity |
| Change receipt PDF layout or fields | `ReceiptPdfGenerator.java` + `ReceiptPdfGeneratorTest.java` |
| Change employee OTP expiry or session TTL | `StaffPortalService.java` (`OTP_TTL_MINUTES`, `SESSION_TTL_HOURS`) |
| Change AI Admin Dashboard toggle/metrics | `AdminSettingsService.java`, `AdminAiInsightsService.java` (see `AI_ADMIN_DASHBOARD_GUIDE.md`) |
| Change RAG chatbot content | Update `USER_HELP_GUIDE.md` and re-index `vector_store` |
| Change cancellation cutoff or max reschedules | `Shop.java` (default cutoff) & `AppointmentService.java` (`MAX_RESCHEDULES`) |
| Change default nearby search radius | `DiscoveryPage.jsx` (`radiusMeters` state) & `ShopService.java` (`DEFAULT_RADIUS_METERS`) |
| Change slot generation rules | `SlotGeneratorService.java` + `SlotGeneratorServiceTest.java` |
| Customize email subjects/templates | `NotificationEmailListener.java` & `PasswordResetEmailService.java` |
| Change JWT expiration time | `application.yml` / `.env` (`JWT_ACCESS_TOKEN_MINUTES`, `JWT_REFRESH_TOKEN_DAYS`) |
| Switch image uploads to MinIO / AWS S3 | Set `STORAGE_PROVIDER=s3` + `S3_*` vars in `.env` (`S3StorageService.java`) |
| Change brand colors or logo | `frontend/tailwind.config.js` & `frontend/public/brand/smartslot-*.svg` |
| Allow a new role/route permission | `SecurityConfig.java` (backend) + `AppRoutes.jsx` / `ProtectedRoute.jsx` (frontend) |

---

## 7. Quick Verification & Debugging Commands

```powershell
# Start DB + MailHog (dev)
cd d:\NestJs\smartslot
docker compose up -d postgres mailhog

# Start EVERYTHING in Docker (DB + MailHog + MinIO + Backend + Frontend)
docker compose --profile full up -d --build

# Run unit tests (fast, no Docker needed)
cd d:\NestJs\smartslot\backend
$env:JAVA_HOME="C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
$mvn="$env:USERPROFILE\.m2\wrapper\dists\apache-maven-3.9.16-bin\4200fbc6\apache-maven-3.9.16\bin\mvn.cmd"
& $mvn test

# Run live PostGIS + 10-thread concurrency integration test (requires smartslot-postgres running)
$env:RUN_PG_IT="true"
& $mvn test -Dtest=SmartSlotPostGisIntegrationTest

# Build frontend production bundle
cd d:\NestJs\smartslot\frontend
npm run build

# Reset database to a clean migrated state (WARNING: deletes local DB data)
cd d:\NestJs\smartslot
docker compose down -v
docker compose up -d postgres mailhog
```

### Helpful Local URLs & Recent Additions (`V18`–`V20`)
- **Latest Migrations:** `V18` (`chat_memory_messages`), `V19` (`audit_logs`), `V20` (`email_verified`, `email_verification_otps`, `password_reset_tokens.otp_code_hash`).
- **Key Security & AI Entry Points:** `RateLimitFilter` + `RedisRateLimitStore` / `InMemoryRateLimitStore`, `OriginCsrfGuardFilter`, `ImageUploadValidator`, `DevOtpHelper` (shows `devOtp` **only** in `dev`/`test` profiles), `AdminAssistantService` (`/api/admin/assistant/ask`), `AdminShopVerificationService` (`/api/admin/shops/{id}/ai-verify`).
- **QR Approval Rule:** `ShopService.toDetailResponse` withholds `checkInToken` until `approvalStatus == APPROVED`; `OwnerDashboardPage`, `OwnerShopsPage`, and `ShopQrModal` mirror this guard.
- **`POST /api/chat` fails at startup with `Google GenAI project-id must be set!`:** Ensure `GEMINI_API_KEY` is populated in `d:\NestJs\smartslot\.env`.
- **Frontend (Dev):** `http://localhost:5173` *(Docker: `http://localhost:3000`)*
- **Swagger / OpenAPI:** `http://localhost:8080/swagger-ui.html` *(enabled in `dev` profile only)*
- **Backend Health:** `http://localhost:8080/actuator/health`
- **Kafka Notifications Pipeline (`KAFKA_ENABLED=true`):** `KafkaConfig`, `KafkaNotificationProducer` (`AFTER_COMMIT`), `KafkaNotificationConsumer` (Email / SMS / Push + 3× retry with 2s backoff → `smartslot.notifications.dlq`), and shared `NotificationEmailSender`. When `KAFKA_ENABLED=false` (default / unit tests), `NotificationEmailListener` handles events directly in-process.
- **Redis (Rate Limit Counters):** `localhost:6379` *(via `docker compose up -d redis`)*
- **Apache Kafka (KRaft):** `localhost:9092` *(via `docker compose up -d kafka`)*
- **MailHog Inbox:** `http://localhost:8025`
- **MinIO Console (optional):** `http://localhost:9001`
