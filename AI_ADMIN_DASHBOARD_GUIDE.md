# AI-Powered Admin Dashboard Guide

This guide explains how the **AI-powered Admin Dashboard** in SmartSlot works end-to-end — database, backend, Spring AI + Gemini integration, frontend UI, date-range filters, the **Settings → Enable AI Dashboard** toggle, and real bugs we hit and fixed along the way.

---

## 1. High-Level Architecture

The core design principle is **Zero Hallucinated Numbers**:
1. PostgreSQL calculates **all** exact metrics, trends, and rankings first.
2. Spring Boot computes a deterministic **Health Score (`0–100`)**.
3. Only that verified JSON snapshot is passed to **Gemini (`gemini-3.5-flash-lite`)** via Spring AI to generate an executive briefing and answer admin questions.
4. If AI is disabled, missing a key, or temporarily unreachable, the dashboard falls back automatically to a **rule-based summary** using the exact same live numbers.

```mermaid
flowchart LR
    UI["AdminDashboardPage.jsx\n(React + Tailwind)"] --> API["AdminController\n(/api/admin/**)"]
    SET["AdminSettingsPage.jsx\n(Settings Toggle)"] --> API

    API --> SSET["AdminSettingsService\n(platform_settings table)"]
    API --> INS["AdminAiInsightsService"]

    INS -->|"Read-only TransactionTemplate"| DB[("PostgreSQL 16\n(Live Metrics & Trends)")]
    INS -->|"JSON Snapshot (No open DB conn)"| AI["Spring AI ChatClient\n(Gemini gemini-3.5-flash-lite)"]
    AI -.->|"Fallback on error / empty key"| RULES["Rule-Based Summary"]
```

---

## 2. Database Schema

### Flyway `V13__create_platform_settings.sql`
Path: `backend/src/main/resources/db/migration/V13__create_platform_settings.sql`

Stores platform-wide administrator preferences in a **singleton table** (`id = 1` enforced by a `CHECK` constraint):

```sql
CREATE TABLE platform_settings (
    id                   SMALLINT    PRIMARY KEY CHECK (id = 1),
    ai_dashboard_enabled BOOLEAN     NOT NULL DEFAULT TRUE,
    updated_by           UUID        REFERENCES users(id) ON DELETE SET NULL,
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
```

- Persisting this in PostgreSQL (instead of `localStorage`) ensures the setting survives refreshes, browser switches, and backend restarts.
- Default is `TRUE` (AI Dashboard ON).

---

## 3. Backend Components

All `/api/admin/**` routes are protected by `hasRole("ADMIN")` in `SecurityConfig.java`.

### A. Repositories (Real SQL Aggregates)
| File | Key Queries Added | Purpose |
|---|---|---|
| `appointment/repository/AppointmentRepository.java` | `countByStatusAndStartTimeGreaterThanEqualAndStartTimeLessThan`, `findDailyBookingCounts`, `findFourHourBookingCounts`, `countByCreatedAtGreaterThanEqual` | Range-filtered counts, 7-day / monthly daily totals, and 4-hour blocks for `Today`. |
| `shop/repository/ShopRepository.java` | `countByCreatedAtGreaterThanEqualAndCreatedAtLessThan`, `countByApprovalStatusAndApprovedAtGreaterThanEqualAndApprovedAtLessThan`, `findTopCategoryInsightsInRange`, `findTopApprovedShopsInRange`, `searchForAdminByStatus`, `searchForAdminAllStatuses` | New/approved shops in range, top categories & top shops in range, and safe admin shop search. |
| `user/repository/UserRepository.java` | `countByCreatedAtGreaterThanEqual`, `countByCreatedAtGreaterThanEqualAndCreatedAtLessThan` | New users in the selected period. |
| `complaint/repository/ComplaintRepository.java` | `countByStatusAndCreatedAtGreaterThanEqualAndCreatedAtLessThan` | New open complaints filed in the selected period. |

> **Why `CAST(... AS INTEGER)` instead of `::int`?**
> Standard SQL `CAST(EXTRACT(HOUR FROM a.start_time AT TIME ZONE 'UTC') AS INTEGER) / 4` works cleanly in both Hibernate 6 and PostgreSQL without risking parameter-parsing surprises.

### B. DTOs (`com.smartslot.admin.dto`)
- **`AdminInsightsResponse.java`**: Full live snapshot returned to the dashboard (`range`, `rangeLabel`, `rangeStart`, `rangeEnd`, all-time `summary`, period metrics including `periodApprovedShops`, `completionRate`, `cancellationRate`, `healthScore`, `dailyTrend`, `topCategories`, `topShops`, `pendingShopsPreview`, `openComplaintsPreview`).
- **`AdminAiBriefResponse.java`**: Structured AI output (`headline`, `healthScore`, `highlights[]`, `alerts[]` with severity + CTA link, `recommendations[]`, `aiGenerated`, `model`, `generatedAt`).
- **`AdminAskRequest.java`** & **`AdminAskResponse.java`**: Input validation (`@NotBlank`, max 500 chars) and answer payload for **Ask AI Analyst**.
- **`AdminSettingsResponse.java`** & **`UpdateAdminSettingsRequest.java`**: Payload for `GET`/`PUT /api/admin/settings`.

### C. Core Services
#### `AdminAiInsightsService.java`
Path: `backend/src/main/java/com/smartslot/admin/service/AdminAiInsightsService.java`

Key responsibilities:
1. **Date-range resolver (`resolveWindow`):**
   - `TODAY`: Current UTC day → **6 four-hour buckets** (`12–4a`, `4–8a`, `8–12p`, `12–4p`, `4–8p`, `8–12a`).
   - `WEEK` *(default)*: Last 7 days ending today → **7 daily buckets** (`Mon`, `Tue`, …).
   - `MONTH`: Current calendar month → **weekly buckets** (`Dec 1–7`, `Dec 8–14`, `Dec 15–21`, `Dec 22–28`, `Dec 29–31`).
2. **Deterministic Health Score (`0–100`):**
   - Starts at `100`, deducts for pending approval backlog (up to `-25`), open complaints (up to `-30`), cancellation rate above `10%` (up to `-20`), and low completion rate below `75%` when at least `5` bookings are settled (up to `-15`). Clamped to `15–100`.
3. **Read-Only `TransactionTemplate` (Crucial Pattern!):**
   - Calling `this.buildInsights(range)` directly from `generateAiBrief()` or `askPlatformData()` would **bypass** Spring's `@Transactional` proxy and cause a `LazyInitializationException` (since `open-in-view: false`).
   - Wrapping `buildInsights(range)` in `readOnlyTx.execute(...)` solves both problems:
     1. Initializes all lazy associations (`category`, `owner`, `shop`) safely into Java records.
     2. Releases the PostgreSQL connection **before** making the slow external HTTP call to Gemini.
4. **Safe AI Integration (`ObjectProvider<ChatClient.Builder>`):**
   - Uses `ObjectProvider` instead of mandatory constructor injection so the app and unit tests still start cleanly even when `GEMINI_API_KEY` is blank.
   - Instructs Gemini to return **strict JSON** for `ai-brief`, strips optional markdown fences (```` ```json ````), and validates every `actionPath` against an **allow-list** of valid `/admin/...` routes so AI can never link to an unknown path.
   - Falls back cleanly to `buildRuleBasedBrief()` / `buildFallbackAnswer()` if Gemini fails or returns blank/malformed text.
5. **Why `Map.ofEntries(...)`?**
   - Java's `Map.of(...)` supports at most 10 key-value pairs; `periodMetrics` has 11 fields (including `approvedShops`), so `Map.ofEntries(...)` is used.

#### `AdminSettingsService.java`
Path: `backend/src/main/java/com/smartslot/admin/service/AdminSettingsService.java`
- Reads and updates the singleton `PlatformSetting` row (`id = 1`), recording `updatedBy` and `updatedAt`.

### D. REST Endpoints (`AdminController.java`)
| Method | Endpoint | Purpose |
|---|---|---|
| `GET` | `/api/admin/dashboard/insights?range=TODAY\|WEEK\|MONTH` | Live KPIs, trend series, top categories, top shops, priority queue. |
| `POST` | `/api/admin/dashboard/ai-brief?range=TODAY\|WEEK\|MONTH` | Gemini executive briefing (or rule-based fallback). |
| `POST` | `/api/admin/dashboard/ask?range=TODAY\|WEEK\|MONTH` | Natural-language Q&A grounded in the selected range's live snapshot. |
| `GET` | `/api/admin/settings` | Fetch persisted platform settings (`aiDashboardEnabled`). |
| `PUT` | `/api/admin/settings` | Update `aiDashboardEnabled`. |
| `GET` | `/api/admin/shops?status=...&q=...&page=...&size=...` | Admin shop list with fixed `status` filter and debounced search bar. |

---

## 4. Frontend Components

### A. API Helper (`frontend/src/api/adminApi.js`)
- `getDashboardInsights(range)`
- `getAiBrief(range)`
- `askDashboardAi(question, range)`
- `getSettings()`
- `updateSettings(payload)`

### B. Admin Dashboard (`frontend/src/pages/admin/AdminDashboardPage.jsx`)
- **Date Range Filter:** `Today` / `This Week` / `This Month` segmented control in the header. Changing it updates KPIs, trend chart, status mix, Top Categories, Top Shops, Executive AI Briefing, and Ask AI Analyst context.
- **Race-Condition Protection:** `insightsReqRef` and `briefReqRef` ignore stale out-of-order responses when switching ranges quickly.
- **Gating by Setting (`aiEnabled`):**
  - When **ON (`true`)**: Fetches `ai-brief`, shows the **AI Powered** badge, **Executive AI Briefing** (with SVG `HealthRing`), **Ask AI Analyst** panel, and **Refresh AI Brief** button.
  - When **OFF (`false`)**: Makes **zero** AI API calls, hides the AI sections, expands **Booking Activity** chart to full width (`lg:col-span-12`), and shows a subtle **Enable AI** link to `/admin/settings`.
- **Clean Markdown Rendering (`FormattedAiAnswer`):** Renders `**bold**`, `*italic*`, and bullet lines (`* ` / `- `) in **Ask AI Analyst** answers so raw asterisks never leak into the UI.
- **Zero Extra Chart Dependencies:** Both the stacked **Booking Activity** bar chart (Completed / Confirmed / Cancelled with hover tooltips) and the **HealthRing** SVG gauge are pure React + Tailwind.
- **Dark Mode Support:** Uses explicit `dark:` styles across all cards, plus global `.bg-slate-50/70` and `.bg-slate-200/70` overrides in `frontend/src/index.css`.

### C. Settings Page & Navigation
- **`frontend/src/pages/admin/AdminSettingsPage.jsx`**: Toggle switch for **Enable AI Dashboard** with live status badge, ON/OFF preview cards, and instant save toast.
- **`frontend/src/components/layout/AdminLayout.jsx`**: Added **Settings** menu item (`Settings` icon).
- **`frontend/src/routes/AppRoutes.jsx`**: Added lazy route `/admin/settings`.

---

## 5. Issues Encountered & How We Fixed Them

| Issue | Root Cause | Fix |
|---|---|---|
| `POST /api/admin/dashboard/ai-brief` returned `500` | Self-invocation (`this.buildInsights(...)`) bypassed `@Transactional(readOnly = true)`, causing `LazyInitializationException` with `open-in-view: false`. | Wrapped DB read inside a read-only `TransactionTemplate` in `AdminAiInsightsService.java`. |
| `GET /api/admin/shops?status=PENDING` returned `500` | Passing `null` `:query` into PostgreSQL `LOWER(CONCAT('%', :query, '%'))` threw `LOWER(bytea)` error. | Split into `findByApprovalStatus` (when `q` is empty) and non-null pre-lowercased `:pattern` queries (`searchForAdminByStatus` / `searchForAdminAllStatuses`). |
| Dark mode showed bright white boxes in **Recommended Actions** & **Ask AI Analyst** | `index.css` covered `bg-slate-50/60` and `bg-slate-50/50`, but missed `bg-slate-50/70` and `bg-slate-200/70`. | Added dark-mode rules in `index.css` plus explicit `dark:` classes in `AdminDashboardPage.jsx`. |
| Raw `**bold**` stars in Ask AI Analyst answers | Gemini formatted lists with Markdown while the card rendered plain text. | Added `FormattedAiAnswer` + `renderInlineMarkdown` helper in `AdminDashboardPage.jsx`. |
| **Approved Shops** showed `5` even on **Today** | Card read all-time `stats.approvedShops` instead of period `approved_at`. | Added `countByApprovalStatusAndApprovedAtGreaterThanEqualAndApprovedAtLessThan` and `periodApprovedShops`. |
| Leftover `IT Shop *` records in Top Shops | `SmartSlotPostGisIntegrationTest` didn't clean up after itself on the dev DB. | Deleted all `64` test shops / `32` test users in one SQL transaction and added `finally { cleanupTestData(...); }` in the test. |

---

## 6. How to Extend This in the Future

1. **Add more metrics to the AI snapshot** (e.g., revenue, latest approved shop name/time):
   - Add a repository query → add a field to `AdminInsightsResponse` → include it in `toPromptSnapshot(...)` in `AdminAiInsightsService.java`. Gemini will immediately be able to reference it accurately!
2. **Add more Admin Settings** (e.g., default date range, cancellation cutoff defaults, reminder hours):
   - Create a new Flyway migration `V14__...sql` adding columns to `platform_settings` (never edit `V1`–`V13`).
   - Add the field to `PlatformSetting`, `AdminSettingsResponse`, `UpdateAdminSettingsRequest`, `AdminSettingsService`, and render a toggle/input on `AdminSettingsPage.jsx`.
3. **Cache AI Briefings** (optional for high traffic):
   - Cache `AdminAiBriefResponse` per `range` for 5–15 minutes (in-memory or Redis) so repeated dashboard refreshes don't hit Gemini on every page load.
4. **Update Chatbot Knowledge Base:**
   - Remember that the **Help Chatbot** reads `USER_HELP_GUIDE.md` via `pgvector` RAG. If you want the public/admin help chatbot to explain the new Settings toggle and dashboard filters, update `USER_HELP_GUIDE.md` and trigger `POST /api/admin/chat/reindex`.

---

## 7. AI Admin Assistant (`/admin/assistant`) & AI Shop Verification

### A. AI Admin Assistant (`AdminAssistantService.java`)
Upgrades both `POST /api/admin/assistant/ask` and the inline `POST /api/admin/dashboard/ask` widget to return **structured KPI pills, interactive charts, and concise summaries** from live, `ADMIN`-authorized PostgreSQL aggregates:

| Example Question | Detected Intent | Chart Type | Data Source |
|---|---|---|---|
| *"Which shops received the most bookings this month?"* | `TOP_SHOPS_BOOKINGS` | `BAR` | `ShopRepository.findShopBookingsInRange` |
| *"Show shops with declining ratings."* | `DECLINING_RATINGS` | `COMPARISON` (last 30d vs prior) / watch-list `BAR` | `ShopRepository.findShopsWithDecliningRatings` |
| *"How many bookings were cancelled this week?"* | `CANCELLED_BOOKINGS` | `BAR` (by shop) / `STACKED_BAR` | `AppointmentRepository` + `findShopBookingsInRange` |
| *"Which service category generates the most revenue?"* | `CATEGORY_REVENUE` | `BAR` (`₹` billed & collected) | `ShopRepository.findCategoryRevenueInRange` |

- **Zero Hallucinated Charts:** KPIs and chart data are computed strictly from SQL inside a read-only `TransactionTemplate`. Gemini only writes the executive narrative using `<<<ADMIN_QUESTION>>>` prompt-injection framing, and falls back to live-data summaries when Gemini is unavailable.
- **Auto Date Range Detection:** Phrases like `today`, `this week`, `this month`, and `all time` inside the question override the selected dropdown automatically.
- **Daily Quota:** `150` AI questions/day per admin account via `RateLimitStore` (shared across instances with Redis).
- **Frontend:** `AdminAssistantPage.jsx` (`/admin/assistant`), `AdminAssistantChart.jsx` (`BAR`, `COMPARISON`, `STACKED_BAR` + `AssistantMetricPills`), and inline chart preview in `AdminDashboardPage.jsx`.

### B. AI Shop Verification Assistant (`AdminShopVerificationService.java`)
- Endpoint: `POST /api/admin/shops/{id}/ai-verify` (UI card `ShopVerificationAssistantCard.jsx` inside `AdminShopDetailPage.jsx`).
- Extracts submitted shop details, checks missing required fields and business inconsistencies deterministically, summarizes the application with optional Gemini enrichment (`<<<SHOP_APPLICATION_DATA>>>` framing + rule-based fallback), and writes an `audit_logs` entry. Final approval always remains with the human admin.
