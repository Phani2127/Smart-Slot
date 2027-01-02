package com.smartslot.chatbot.service;

import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * PostgreSQL-backed implementation of Spring AI's {@link ChatMemoryRepository}.
 * Stores conversation turns in {@code chat_memory_messages} (created by Flyway V18)
 * so chatbot memory survives backend restarts and scales cleanly across instances.
 *
 * <p>System messages are intentionally skipped so RAG context dumps and grounding
 * instructions are never duplicated inside persisted history.
 */
@Repository
@ConditionalOnProperty(name = "app.chatbot.enabled", havingValue = "true")
public class PostgresChatMemoryRepository implements ChatMemoryRepository {

    private final JdbcTemplate jdbcTemplate;

    public PostgresChatMemoryRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<String> findConversationIds() {
        return jdbcTemplate.queryForList(
                "SELECT DISTINCT conversation_id FROM chat_memory_messages ORDER BY conversation_id",
                String.class
        );
    }

    @Override
    public List<Message> findByConversationId(String conversationId) {
        return jdbcTemplate.query(
                """
                SELECT message_type, content
                FROM chat_memory_messages
                WHERE conversation_id = ?
                ORDER BY id ASC
                """,
                (rs, rowNum) -> mapMessage(rs.getString("message_type"), rs.getString("content")),
                conversationId
        );
    }

    @Override
    @Transactional
    public void saveAll(String conversationId, List<Message> messages) {
        jdbcTemplate.update("DELETE FROM chat_memory_messages WHERE conversation_id = ?", conversationId);
        if (messages == null || messages.isEmpty()) {
            return;
        }
        List<Message> persistable = messages.stream()
                .filter(m -> m != null && m.getMessageType() != MessageType.SYSTEM)
                .filter(m -> m.getText() != null && !m.getText().isBlank())
                .toList();
        if (persistable.isEmpty()) {
            return;
        }
        jdbcTemplate.batchUpdate(
                """
                INSERT INTO chat_memory_messages (conversation_id, message_type, content)
                VALUES (?, ?, ?)
                """,
                persistable,
                persistable.size(),
                (ps, message) -> {
                    ps.setString(1, conversationId);
                    ps.setString(2, message.getMessageType().name());
                    ps.setString(3, stripFraming(message.getText()));
                }
        );
    }

    private String stripFraming(String text) {
        if (text == null) return "";
        return text
                .replace("<<<USER_QUESTION>>>\n", "")
                .replace("\n<<<END_USER_QUESTION>>>", "")
                .trim();
    }

    @Override
    @Transactional
    public void deleteByConversationId(String conversationId) {
        jdbcTemplate.update("DELETE FROM chat_memory_messages WHERE conversation_id = ?", conversationId);
    }

    private Message mapMessage(String type, String content) {
        if ("USER".equalsIgnoreCase(type)) {
            return new UserMessage(content);
        }
        if ("ASSISTANT".equalsIgnoreCase(type)) {
            return new AssistantMessage(content);
        }
        return new SystemMessage(content);
    }
}
