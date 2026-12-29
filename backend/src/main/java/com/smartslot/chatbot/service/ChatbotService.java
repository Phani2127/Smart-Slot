package com.smartslot.chatbot.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartslot.chatbot.dto.ChatResponse;
import com.smartslot.chatbot.dto.ChatSourceDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * Performs Retrieval-Augmented Generation (RAG) in both blocking and streaming (SSE) modes:
 * 1. Embeds the user's question with Gemini (handled automatically by Spring AI VectorStore).
 * 2. Runs cosine-similarity vector search in PostgreSQL pgvector.
 * 3. Sends the retrieved chunks + question to Gemini chat model for a grounded answer.
 */
@Service
@ConditionalOnProperty(name = "app.chatbot.enabled", havingValue = "true")
public class ChatbotService {

    private static final Logger log = LoggerFactory.getLogger(ChatbotService.class);
    private static final int TOP_K = 5;
    private static final double SIMILARITY_THRESHOLD = 0.35;
    private static final long STREAM_TIMEOUT_MS = 60_000L;
    private static final String NO_MATCH_MESSAGE =
            "I couldn't find relevant information for that question in the SmartSlot help guide. " +
                    "Try rephrasing your question, or contact the shop or platform admin for help.";

    private final VectorStore vectorStore;
    private final ChatClient chatClient;
    private final ObjectMapper objectMapper;

    public ChatbotService(VectorStore vectorStore,
                          ChatClient smartSlotChatClient,
                          ObjectMapper objectMapper) {
        this.vectorStore = vectorStore;
        this.chatClient = smartSlotChatClient;
        this.objectMapper = objectMapper;
    }

    public ChatResponse ask(String question) {
        List<Document> matches = retrieveMatches(question);
        if (matches.isEmpty()) {
            return new ChatResponse(NO_MATCH_MESSAGE, List.of());
        }

        String prompt = buildPrompt(question, matches);
        String answer = chatClient.prompt()
                .user(prompt)
                .call()
                .content();

        return new ChatResponse(answer, toSources(matches));
    }

    /**
     * Streams retrieved sources first, then emits Gemini answer tokens over SSE so
     * users see responses immediately without waiting for the full completion.
     */
    public SseEmitter stream(String question) {
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        AtomicBoolean closed = new AtomicBoolean(false);
        emitter.onCompletion(() -> closed.set(true));
        emitter.onTimeout(() -> {
            closed.set(true);
            emitter.complete();
        });
        emitter.onError(ex -> closed.set(true));

        CompletableFuture.runAsync(() -> {
            try {
                List<Document> matches = retrieveMatches(question);
                if (closed.get()) {
                    return;
                }

                if (matches.isEmpty()) {
                    sendEvent(emitter, closed, "sources", List.of());
                    sendEvent(emitter, closed, "token", Map.of("text", NO_MATCH_MESSAGE));
                    sendEvent(emitter, closed, "done", Map.of());
                    if (!closed.getAndSet(true)) {
                        emitter.complete();
                    }
                    return;
                }

                sendEvent(emitter, closed, "sources", toSources(matches));
                String prompt = buildPrompt(question, matches);

                chatClient.prompt()
                        .user(prompt)
                        .stream()
                        .content()
                        .doOnNext(chunk -> {
                            if (chunk != null && !chunk.isEmpty()) {
                                sendEvent(emitter, closed, "token", Map.of("text", chunk));
                            }
                        })
                        .doOnError(err -> {
                            log.error("Streaming chat error: {}", err.getMessage());
                            sendEvent(emitter, closed, "error",
                                    Map.of("message", "Sorry, the assistant encountered an error while responding."));
                            if (!closed.getAndSet(true)) {
                                emitter.complete();
                            }
                        })
                        .doOnComplete(() -> {
                            sendEvent(emitter, closed, "done", Map.of());
                            if (!closed.getAndSet(true)) {
                                emitter.complete();
                            }
                        })
                        .blockLast();
            } catch (Exception ex) {
                log.error("Failed to stream chat response: {}", ex.getMessage());
                sendEvent(emitter, closed, "error",
                        Map.of("message", "Sorry, the help assistant is temporarily unavailable."));
                if (!closed.getAndSet(true)) {
                    emitter.complete();
                }
            }
        });

        return emitter;
    }

    private List<Document> retrieveMatches(String question) {
        SearchRequest searchRequest = SearchRequest.builder()
                .query(question.trim())
                .topK(TOP_K)
                .similarityThreshold(SIMILARITY_THRESHOLD)
                .build();
        List<Document> matches = vectorStore.similaritySearch(searchRequest);
        return matches == null ? List.of() : matches;
    }

    private String buildPrompt(String question, List<Document> matches) {
        String context = matches.stream()
                .map(doc -> {
                    String section = String.valueOf(doc.getMetadata().getOrDefault("section", "SmartSlot Help Guide"));
                    return "[Section: " + section + "]\n" + doc.getText();
                })
                .collect(Collectors.joining("\n\n---\n\n"));

        return """
                Use ONLY the following SmartSlot documentation context to answer the user's question.

                Context:
                %s

                User Question:
                %s
                """.formatted(context, question.trim());
    }

    private List<ChatSourceDto> toSources(List<Document> matches) {
        return matches.stream()
                .map(doc -> new ChatSourceDto(
                        String.valueOf(doc.getMetadata().getOrDefault("section", "SmartSlot Help Guide")),
                        doc.getScore() != null ? Math.round(doc.getScore() * 1000.0) / 1000.0 : 0.0,
                        buildExcerpt(doc.getText())
                ))
                .toList();
    }

    private void sendEvent(SseEmitter emitter, AtomicBoolean closed, String eventName, Object payload) {
        if (closed.get()) {
            return;
        }
        try {
            String json = objectMapper.writeValueAsString(payload);
            emitter.send(SseEmitter.event().name(eventName).data(json));
        } catch (IOException | IllegalStateException ex) {
            closed.set(true);
        }
    }

    private String buildExcerpt(String text) {
        if (text == null) {
            return "";
        }
        String singleLine = text.replaceAll("\\s+", " ").trim();
        return singleLine.length() > 140 ? singleLine.substring(0, 140) + "..." : singleLine;
    }
}
