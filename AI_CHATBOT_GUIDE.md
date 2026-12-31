# SmartSlot — AI Help Chatbot (RAG) Guide & Code Explanation

This guide explains **how SmartSlot's AI Help Chatbot works end-to-end**, walking through every database script, Spring AI backend class, REST/SSE endpoint, security rule, and React component.

SmartSlot uses **Retrieval-Augmented Generation (RAG)**: instead of letting an LLM guess how the app works, it retrieves the most relevant sections of `USER_HELP_GUIDE.md` from **PostgreSQL (`pgvector`)** and instructs **Gemini** to answer strictly from that context.

---

## 1. Architecture Overview

### Phase A — Offline / Startup Indexing Pipeline
Runs automatically once after Spring Boot starts (only if `vector_store` is empty) or manually via `POST /api/admin/chat/reindex`.

```mermaid
flowchart LR
    Doc["USER_HELP_GUIDE.md"] --> Reader["MarkdownDocumentReader"]
    Reader --> Splitter["TokenTextSplitter (450 tokens)"]
    Splitter --> Meta["Attach metadata (source, chunkIndex, section)"]
    Meta --> Embed["Gemini Embedding (gemini-embedding-001, 768 dims)"]
    Embed --> DB["PostgreSQL pgvector (vector_store + HNSW index)"]
```

### Phase B — Live Question & Streaming Pipeline
Runs every time a logged-in user asks a question in `ChatWidget.jsx`.

```mermaid
sequenceDiagram
    actor User
    participant UI as ChatWidget.jsx
    participant API as chatApi.js (fetch SSE)
    participant Ctrl as ChatbotController
    participant Svc as ChatbotService
    participant PG as pgvector (vector_store)
    participant LLM as Gemini Chat Model

    User->>UI: Types question / clicks role starter
    UI->>API: askStream(question, callbacks, AbortSignal)
    API->>Ctrl: POST /api/chat/stream (HttpOnly cookie)
    Ctrl->>Svc: stream(question)
    Svc->>PG: similaritySearch(topK=5, threshold=0.35)
    PG-->>Svc: Matching chunks + cosine scores
    Svc-->>API: event: sources
    Svc->>LLM: System prompt + retrieved context + question
    loop Token chunks
        LLM-->>Svc: Streamed text chunk
        Svc-->>API: event: token
        API-->>UI: Queue word slices (28ms typing pacing)
    end
    Svc-->>API: event: done
    UI-->>User: Final formatted answer + expandable Sources
```

---

## 2. File Map

| Layer | File | Responsibility |
|---|---|---|
| **DB Migrations** | `backend/src/main/resources/db/migration/V9__add_pgvector_rag_store.sql`, `V18__create_chat_memory.sql` | Enables `vector` extension (`vector_store` 768 dims + HNSW) and creates `chat_memory_messages` for persistent per-user memory |
| **Config** | `backend/src/main/resources/application.yml` | Gemini chat/embedding model config, `pgvector` settings, `app.chatbot.*` flags (`memory-max-messages`) |
| **Bean Config** | `backend/src/main/java/com/smartslot/chatbot/config/ChatbotConfig.java` | Configures `ChatMemory` (`MessageWindowChatMemory`) and `ChatClient` bean with `MessageChatMemoryAdvisor` + grounding system prompt |
| **Memory Repo** | `backend/src/main/java/com/smartslot/chatbot/service/PostgresChatMemoryRepository.java` | Implements Spring AI `ChatMemoryRepository` backed by PostgreSQL (`chat_memory_messages`) |
| **Indexer** | `backend/src/main/java/com/smartslot/chatbot/service/KnowledgeBaseIndexerService.java` | Chunks `USER_HELP_GUIDE.md`, embeds with Gemini in batches of 20, saves to `vector_store` |
| **RAG Service** | `backend/src/main/java/com/smartslot/chatbot/service/ChatbotService.java` | Per-user scoped memory, follow-up query augmentation, similarity search, blocking (`ask`), SSE (`stream`), `getHistory`, `clearHistory` |
| **Controller** | `backend/src/main/java/com/smartslot/chatbot/controller/ChatbotController.java` | `/api/chat`, `/api/chat/stream`, `GET`/`DELETE /api/chat/history`, `/api/chat/status`, `/api/admin/chat/reindex` |
| **DTOs** | `backend/src/main/java/com/smartslot/chatbot/dto/*.java` | `ChatRequest`, `ChatResponse`, `ChatSourceDto`, `ChatHistoryMessageDto`, `ReindexResponse` |
| **Security** | `backend/src/main/java/com/smartslot/security/SecurityConfig.java` | Permits `GET /api/chat/status`, requires login for `POST /api/chat*`, requires `ADMIN` for reindex |
| **Frontend API** | `frontend/src/api/chatApi.js` | `fetch()` SSE stream parser (`sources`, `token`, `error`, `done`) |
| **Frontend UI** | `frontend/src/components/common/ChatWidget.jsx` | Floating assistant button, role-based starters, smooth typing queue, markdown rendering, `/staff/*` hiding |

---

## 3. Database Schema (`V9__add_pgvector_rag_store.sql`)

```sql
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE IF NOT EXISTS vector_store (
    id        UUID DEFAULT gen_random_uuid() PRIMARY KEY,
    content   TEXT,
    metadata  JSONB,
    embedding vector(768)
);

CREATE INDEX IF NOT EXISTS idx_vector_store_embedding_hnsw
    ON vector_store USING hnsw (embedding vector_cosine_ops);
```

- **`vector(768)`** matches `spring.ai.google.genai.embedding.text.options.dimensions: 768` (`gemini-embedding-001`). Changing the dimension requires updating both the table column and `application.yml`.
- **`metadata JSONB`** stores `{ "source": "USER_HELP_GUIDE.md", "chunkIndex": 0, "section": "..." }` so we can safely delete/replace chunks for a single document during re-indexing and display section names in the UI.
- **`HNSW` index with `vector_cosine_ops`** enables fast approximate nearest-neighbor cosine similarity searches instead of scanning every row.

---

## 4. Configuration (`application.yml` & `ChatbotConfig.java`)

### `application.yml`
```yaml
spring:
  ai:
    google:
      genai:
        api-key: ${GEMINI_API_KEY:}
        chat:
          options:
            model: ${GEMINI_CHAT_MODEL:gemini-3.5-flash-lite}
            temperature: 0.2
            max-output-tokens: 1024
        embedding:
          api-key: ${GEMINI_API_KEY:}
          text:
            options:
              model: ${GEMINI_EMBEDDING_MODEL:gemini-embedding-001}
              dimensions: 768
    vectorstore:
      pgvector:
        index-type: HNSW
        distance-type: COSINE_DISTANCE
        dimensions: 768
        initialize-schema: false   # Flyway manages vector_store via V9
        table-name: vector_store

app:
  chatbot:
    enabled: ${CHATBOT_ENABLED:false}
    doc-path: ${CHATBOT_DOC_PATH:../USER_HELP_GUIDE.md}
```

- **`temperature: 0.2`** keeps answers deterministic and factual rather than creative.
- **`initialize-schema: false`** ensures **Flyway** (`V9`), not Spring AI auto-DDL, owns the database schema.
- **`@ConditionalOnProperty(name = "app.chatbot.enabled", havingValue = "true")`** is applied on `ChatbotConfig`, `ChatbotController`, `ChatbotService`, and `KnowledgeBaseIndexerService` so the chatbot can be toggled cleanly with `CHATBOT_ENABLED`.
- **Important startup note:** Spring AI's `googleGenAiEmbeddingConnectionDetails` auto-configuration requires a non-empty `GEMINI_API_KEY` in `.env` — if it is blank, Spring AI falls back to Vertex AI mode and throws `Google GenAI project-id must be set!`.

### `ChatbotConfig.java` — Grounding System Prompt
The `smartSlotChatClient` bean attaches a system prompt enforcing 6 rules:
1. Answer **strictly** using the provided SmartSlot documentation context.
2. If the context does not contain the answer, say so and suggest contacting the shop or platform admin.
3. Never invent features, prices, discounts, routes, or policies.
4. Give clear step-by-step instructions for tasks.
5. **Friendly screen names only** (e.g., *Discover*, *My Appointments*, *Owner Portal → My Shops*) — never leak raw URL paths, HTTP codes, or internal enum names.
6. Keep responses structured and beginner-friendly.

---

## 5. Document Chunking & Indexing (`KnowledgeBaseIndexerService.java`)

### Step 1: Automatic Startup Check (`indexOnStartupIfEmpty`)
```java
@EventListener(ApplicationReadyEvent.class)
public void indexOnStartupIfEmpty() {
    long count = getIndexedChunkCount();
    if (count > 0) {
        log.info("SmartSlot RAG vector_store already has {} indexed chunks; skipping auto-index", count);
        return;
    }
    ReindexResponse result = reindex();
    ...
}
```
- Runs on `ApplicationReadyEvent` (after the server, DataSource, and Flyway migrations are ready).
- If `SELECT COUNT(*) FROM vector_store` is **`> 0`**, it skips embedding on startup so restarts are fast and don't waste Gemini API quota.
- If `count == 0`, it automatically chunks, embeds, and inserts the whole guide.
- Errors are caught and logged so a temporary network/quota issue never crashes backend startup — an admin can retry anytime via `POST /api/admin/chat/reindex`.

### Step 2: Resolving the Source File (`resolveHelpGuideResource`)
1. Checks the filesystem path `app.chatbot.doc-path` (defaults to `../USER_HELP_GUIDE.md` so editing the root guide works immediately in dev).
2. Falls back to `classpath:docs/USER_HELP_GUIDE.md` when packaged inside a Docker JAR.

### Step 3: Splitting Markdown into Semantic Chunks (`reindex`)
1. **`MarkdownDocumentReader`** parses `USER_HELP_GUIDE.md` while keeping code blocks and blockquotes intact (`withHorizontalRuleCreateDocument(false)` avoids creating empty junk chunks on `---` dividers).
2. **`TokenTextSplitter`** subdivides long sections:
   - `chunkSize(450)` — keeps each chunk focused for accurate similarity matching.
   - `minChunkSizeChars(120)` / `minChunkLengthToEmbed(20)` — avoids tiny meaningless fragments.
   - `maxNumChunks(200)` — safety ceiling against runaway chunking.
3. **Metadata enrichment** sets `source`, `chunkIndex`, and `section` (extracted from markdown heading metadata or the first `#` line).
4. **Atomic refresh & batched embedding:**
   ```java
   jdbcTemplate.update("DELETE FROM vector_store WHERE metadata->>'source' = ?", DOC_SOURCE_NAME);

   int batchSize = 20;
   for (int i = 0; i < enriched.size(); i += batchSize) {
       List<Document> batch = enriched.subList(i, Math.min(i + batchSize, enriched.size()));
       vectorStore.add(batch); // automatically calls Gemini embedding API & inserts rows
   }
   ```
   Batching 20 documents per call prevents payload size errors and rate-limit spikes.

---

## 6. Vector Retrieval & Streaming (`ChatbotService.java`)

### Constants & Tuning
- `TOP_K = 5` — fetches the 5 closest chunks to the user's question.
- `SIMILARITY_THRESHOLD = 0.35` — drops unrelated chunks. If **0** chunks pass, Gemini is **not called at all** and `NO_MATCH_MESSAGE` is returned immediately (saves tokens and prevents hallucination).
- `STREAM_TIMEOUT_MS = 60_000L` — caps SSE connections at 60 seconds.

### How `retrieveMatches` Works
```java
SearchRequest searchRequest = SearchRequest.builder()
        .query(question.trim())
        .topK(TOP_K)
        .similarityThreshold(SIMILARITY_THRESHOLD)
        .build();
List<Document> matches = vectorStore.similaritySearch(searchRequest);
```
Behind the scenes, Spring AI automatically:
1. Sends `question` to `gemini-embedding-001` to get a 768-dim query vector.
2. Runs a cosine similarity query against `vector_store` using the HNSW index.
3. Filters rows with score `>= 0.35` and returns up to `5` `Document` objects with their `score` and `metadata`.

### Prompt Construction (`buildPrompt`)
Each retrieved chunk is formatted as:
```text
[Section: <heading>]
<chunk text>

---

[Section: <heading>]
<chunk text>
```
Combined with `"Use ONLY the following SmartSlot documentation context..."` and the user's question, this grounds Gemini's response tightly.

### Blocking Mode (`ask`) vs Streaming Mode (`stream`)
- **`ask(question)`** calls `chatClient.prompt().user(prompt).call().content()` and returns `ChatResponse(answer, sources)`.
- **`stream(question)`** creates an `SseEmitter(60_000L)` with an `AtomicBoolean closed` guard (preventing double-complete or writes after client disconnect) and runs inside `CompletableFuture.runAsync(...)`:
  1. Emits **`event: sources`** first (array of `{ section, score, excerpt }`) so citations appear right away.
  2. Streams tokens via `chatClient.prompt().user(prompt).stream().content()`.
  3. On each chunk, emits **`event: token`** with JSON `{"text":"..."}`.
  4. On completion, emits **`event: done`** and calls `emitter.complete()`.
  5. On failure, emits **`event: error`** with a friendly message and completes the emitter.
  - Because `sources`, `token`, `error`, and `done` all carry JSON payloads serialized with `ObjectMapper`, newlines and special characters inside markdown never break SSE framing.

---

## 7. REST Endpoints & Security

### `ChatbotController.java`
| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/chat` | Authenticated | Blocking RAG Q&A with persistent per-user chat memory returning `{ answer, sources }` |
| `POST` | `/api/chat/stream` | Authenticated | SSE stream (`text/event-stream`) emitting `sources`, `token`, `done`, `error` with persistent chat memory |
| `GET` | `/api/chat/history` | Authenticated | Returns the logged-in user's saved messages (`?conversationId=default`) |
| `DELETE` | `/api/chat/history` | Authenticated | Clears the logged-in user's saved memory (`?conversationId=default`) |
| `GET` | `/api/chat/status` | Public | Returns `{ enabled, indexedChunks, source }` |
| `POST` | `/api/admin/chat/reindex` | `ADMIN` | Re-chunks `USER_HELP_GUIDE.md`, regenerates embeddings, replaces `vector_store` rows |

### Important SSE Headers
On `POST /api/chat/stream`:
```java
response.setHeader("X-Accel-Buffering", "no");
response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform");
```
- `X-Accel-Buffering: no` stops Nginx / reverse proxies from buffering the whole answer before sending.
- `no-transform` stops compression/proxy middleware from holding back small token frames.

### `SecurityConfig.java` Protection
- `.dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()` allows Spring Security to complete async SSE dispatches cleanly.
- `POST /api/chat` and `POST /api/chat/stream` require `.authenticated()` so anonymous visitors cannot burn Gemini token quota.
- `GET /api/chat/status` stays public for health checks.
- `POST /api/admin/chat/reindex` is restricted by `.requestMatchers("/api/admin/**").hasRole("ADMIN")`.

---

## 8. DTOs (`com.smartslot.chatbot.dto`)

- **`ChatRequest(String question)`** — validated with `@NotBlank` and `@Size(max = 1000)` to guard prompt size and token cost.
- **`ChatResponse(String answer, List<ChatSourceDto> sources)`** — blocking endpoint response.
- **`ChatSourceDto(String section, double score, String excerpt)`** — rounded to 3 decimals, excerpt capped at 140 chars.
- **`ReindexResponse(int chunksIndexed, String source)`** — returned by `POST /api/admin/chat/reindex`.

---

## 9. Frontend SSE Client (`frontend/src/api/chatApi.js`)

### Why `fetch()` Instead of `EventSource`?
Browser `EventSource` only supports `GET` requests and cannot send a JSON `POST` body. `chatApi.askStream()` uses `fetch()` with:
- `method: 'POST'`
- `credentials: 'include'` (automatically attaches the `HttpOnly` auth cookie)
- `Accept: text/event-stream`
- `signal` (`AbortController`) so closing/clearing/logging out cancels the stream immediately.

### How SSE Parsing Works
1. Reads binary chunks via `response.body.getReader()` and decodes UTF-8 incrementally with `TextDecoder({ stream: true })`.
2. Accumulates text in `buffer` and splits on blank lines (`\r?\n\r?\n`) — the SSE message delimiter. Keeps the incomplete trailing fragment in `buffer` until the next chunk arrives.
3. For each block, extracts `event:` and `data:` lines, JSON-parses `data:`, and invokes the matching callback: `onSources`, `onToken`, `onError`, or `onDone`.
4. Handles graceful completion if the stream closes without an explicit `done` event.

---

## 10. Frontend UI (`frontend/src/components/common/ChatWidget.jsx`)

Key behaviors built into `ChatWidget.jsx`:

1. **Auth & Route Gating:**
   - Returns `null` when logged out (`!isAuthenticated`) so unauthenticated users don't see or call the chatbot.
   - Returns `null` on the passwordless Employee Staff Portal (`/staff` and `/staff/*`) because employees only need their queue and billing controls.
   - Automatically aborts any active stream and resets state when logging out or navigating onto `/staff/*`.

2. **Role-Specific Starter Questions:**
   - Reads `user.role` from Redux and swaps both the welcome message and quick-tap starter questions:
     - **Customer:** booking, cancellation cutoff, nearby search, rescheduling/reviews.
     - **Shop Owner:** listing/approval, services/staff, hours/breaks/holidays, walk-ins.
     - **Admin:** approving shops, rejecting/blocking users, complaints, categories.

3. **Smooth Typing Pacing (`TYPE_TICK_MS = 28`):**
   - Gemini often emits bursty chunks. `splitIntoSmoothSlices(chunk)` breaks each chunk into word-with-space slices and pushes them into `typingQueueRef`.
   - A single `setInterval` drains one slice every **28 ms** so the answer feels natural and readable without waiting for full generation.
   - `streamDoneRef` ensures the `streaming` spinner only stops after the **entire queue finishes draining**.

4. **Inline Markdown & Sources UI:**
   - Lightweight `MessageText` / `renderInline` renders headings, bullet lists, bold, italic, and inline code without pulling a heavy markdown dependency.
   - Expandable **Sources** dropdown on each bot answer shows the retrieved section title, similarity score, and short excerpt from `USER_HELP_GUIDE.md`.

5. **Responsive & Theme-Ready:**
   - Desktop: compact bottom-right floating panel (`370px` wide).
   - Mobile: safe full-width drawer using `calc(100dvh - 1.5rem)` so mobile browser toolbars and keyboards don't clip the input box.
   - Uses SmartSlot's brand icon (`/brand/smartslot-icon.svg`) and follows the app's light/dark theme variables.

---

## 11. Persistent Per-User Chat Memory (`V18`)

SmartSlot Assistant remembers follow-up questions across turns **and** across browser refreshes/restarts using **Spring AI 1.1.2 `ChatMemory` + `MessageChatMemoryAdvisor`** backed by PostgreSQL.

### 1. Database Table (`V18__create_chat_memory.sql`)
```sql
CREATE TABLE IF NOT EXISTS chat_memory_messages (
    id              BIGSERIAL       PRIMARY KEY,
    conversation_id VARCHAR(128)    NOT NULL,
    message_type    VARCHAR(16)     NOT NULL
        CHECK (message_type IN ('USER', 'ASSISTANT', 'SYSTEM', 'TOOL')),
    content         TEXT            NOT NULL,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_chat_memory_conv_id
    ON chat_memory_messages (conversation_id, id);
```
- **`BIGSERIAL id`** guarantees exact insertion ordering even when a user question and assistant reply are saved within the same millisecond.
- **`conversation_id`** is strictly namespaced per authenticated user (`u:<userId>:<convId>`) so one user can **never** read or clear another user's history.

### 2. Custom Repository (`PostgresChatMemoryRepository.java`)
Implements Spring AI's `ChatMemoryRepository`:
- `findByConversationId(id)` — loads ordered `UserMessage` / `AssistantMessage` turns from Postgres.
- `saveAll(id, messages)` — runs inside `@Transactional`, replaces the rows for that `conversation_id` with the trimmed window returned by `MessageWindowChatMemory`, and **skips `SYSTEM` messages** so grounding rules and RAG context chunks are never duplicated in the database.
- `deleteByConversationId(id)` — removes all messages when the user clicks **Clear**.

### 3. Wiring `MessageWindowChatMemory` & `MessageChatMemoryAdvisor` (`ChatbotConfig.java`)
```java
@Bean
public ChatMemory smartSlotChatMemory(
        PostgresChatMemoryRepository memoryRepository,
        @Value("${app.chatbot.memory-max-messages:16}") int maxMessages) {
    return MessageWindowChatMemory.builder()
            .chatMemoryRepository(memoryRepository)
            .maxMessages(Math.max(2, maxMessages))
            .build();
}

@Bean
public ChatClient smartSlotChatClient(ChatClient.Builder builder, ChatMemory smartSlotChatMemory) {
    return builder
            .defaultSystem(SYSTEM_PROMPT)
            .defaultAdvisors(MessageChatMemoryAdvisor.builder(smartSlotChatMemory).build())
            .build();
}
```
- **`maxMessages: 16`** keeps the last **8 Q&A exchanges** (configurable via `CHATBOT_MEMORY_MAX_MESSAGES`). Old messages automatically roll out of the window so token cost stays bounded.
- When `ChatbotService` passes `.advisors(a -> a.param(ChatMemory.CONVERSATION_ID, scopedConvId))`, Spring AI automatically loads history **before** calling Gemini and saves the new `USER` + `ASSISTANT` messages **after** the response (or stream) finishes.

### 4. Critical Token-Saving Trick: RAG Context in `.system(...)`, Not `.user(...)`
Earlier, RAG chunks were injected inside `.user(prompt)`. With `MessageChatMemoryAdvisor`, that would save thousands of tokens of old doc chunks into PostgreSQL on every single turn!

Now `ChatbotService` splits them cleanly:
- **`.system(ChatbotConfig.SYSTEM_PROMPT + "\n\nDocumentation Context:\n" + context)`** — per-turn retrieved docs + grounding rules (NOT persisted in `chat_memory_messages`).
- **`.user(cleanQuestion)`** — only the user's actual short question (saved cleanly to Postgres!).

### 5. Follow-Up Query Augmentation (`buildContextualSearchQuery`)
If a user asks a short follow-up (`length < 55`), e.g.:
- Turn 1: *"How do I book an appointment?"*
- Turn 2: *"Can I cancel it later?"*

`ChatbotService` appends the previous `USER` message to the pgvector similarity search query so vector retrieval finds the **cancellation** documentation accurately instead of searching only the vague pronoun *"it"*.

### 6. Frontend Restore & Clear (`chatApi.js` + `ChatWidget.jsx`)
- Opening the widget fetches **`GET /api/chat/history?conversationId=default`** once per user session and restores the conversation right below the role-specific welcome message.
- Clicking the **Trash / Clear** button calls **`DELETE /api/chat/history?conversationId=default`** so PostgreSQL memory is wiped cleanly and future questions start fresh.
- Header shows **"Remembers this conversation"** so users know follow-ups work naturally.

### Inspect Chat Memory in DBeaver
```sql
SELECT id, conversation_id, message_type, LEFT(content, 100) AS preview, created_at
FROM chat_memory_messages
ORDER BY id DESC
LIMIT 20;
```

---

## 12. Common Operations & Troubleshooting

### Re-index After Updating `USER_HELP_GUIDE.md`
Because startup auto-indexing skips when `vector_store` already has rows, trigger a re-index after editing `USER_HELP_GUIDE.md`:
- Call **`POST /api/admin/chat/reindex`** while signed in as an **Admin** (or click via Swagger UI / `chatApi.reindex()`).
- Or truncate the table and restart Spring Boot:
  ```sql
  TRUNCATE TABLE vector_store;
  ```

### Inspect Indexed Chunks in DBeaver
```sql
SELECT COUNT(*) FROM vector_store;

SELECT id,
       metadata->>'section' AS section,
       metadata->>'chunkIndex' AS chunk_index,
       LEFT(content, 120) AS preview
FROM vector_store
ORDER BY (metadata->>'chunkIndex')::int
LIMIT 20;
```

### Troubleshooting
| Issue | Cause | Fix |
|---|---|---|
| Startup fails with `Google GenAI project-id must be set!` | `GEMINI_API_KEY` is blank in `.env` | Set a valid `GEMINI_API_KEY` in `d:\NestJs\smartslot\.env` |
| Chatbot returns `NO_MATCH_MESSAGE` for a new feature | `USER_HELP_GUIDE.md` changed but old vectors are still stored | Run `POST /api/admin/chat/reindex` |
| `401 Unauthorized` on `/api/chat/stream` | Not logged in or expired session cookie | Log in again (chatbot intentionally requires auth) |
| Answers appear all at once behind a proxy | Proxy buffering SSE responses | Verify `X-Accel-Buffering: no` and `Cache-Control: no-cache, no-transform` |

---

## 13. Key Design Decisions (Interview Talking Points)
- **Why RAG instead of fine-tuning?** Help docs change often; updating `vector_store` via `/reindex` takes seconds and guarantees zero training cost with traceable source citations.
- **Why `pgvector` instead of a separate vector DB?** SmartSlot already runs PostgreSQL 16 (with PostGIS). Adding `pgvector` keeps transactions, backups, Docker Compose, and ops in one database.
- **Why HNSW + cosine similarity?** Cosine distance measures semantic direction rather than text length, and HNSW scales fast for approximate nearest-neighbor retrieval.
- **Why `SIMILARITY_THRESHOLD = 0.35`?** Short-circuiting low-confidence questions avoids unnecessary Gemini calls and stops hallucinations.
- **Why `HttpOnly` auth on `/api/chat*`?** Prevents anonymous bots from draining LLM token quota while still keeping `GET /api/chat/status` public for health probes.
