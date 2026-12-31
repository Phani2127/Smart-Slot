-- ============================================================
-- V18: Persistent Per-User Chatbot Memory (Spring AI ChatMemory)
-- ============================================================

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
