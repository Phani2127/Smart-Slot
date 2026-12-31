package com.smartslot.chatbot.controller;

import com.smartslot.chatbot.dto.ChatHistoryMessageDto;
import com.smartslot.chatbot.dto.ChatRequest;
import com.smartslot.chatbot.dto.ChatResponse;
import com.smartslot.chatbot.dto.ReindexResponse;
import com.smartslot.chatbot.service.ChatbotService;
import com.smartslot.chatbot.service.KnowledgeBaseIndexerService;
import com.smartslot.common.dto.MessageResponse;
import com.smartslot.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.Map;

@RestController
@ConditionalOnProperty(name = "app.chatbot.enabled", havingValue = "true")
@Tag(name = "Chatbot (RAG + Memory)", description = "Spring AI + Gemini + pgvector help assistant with persistent per-user chat memory")
public class ChatbotController {

    private final ChatbotService chatbotService;
    private final KnowledgeBaseIndexerService indexerService;

    public ChatbotController(ChatbotService chatbotService,
                             KnowledgeBaseIndexerService indexerService) {
        this.chatbotService = chatbotService;
        this.indexerService = indexerService;
    }

    @PostMapping("/api/chat")
    @Operation(summary = "Ask SmartSlot AI a question using pgvector similarity search, Gemini, and persistent chat memory")
    public ChatResponse ask(@AuthenticationPrincipal UserPrincipal principal,
                            @Valid @RequestBody ChatRequest request) {
        return chatbotService.ask(principal.getId(), request.conversationId(), request.question());
    }

    @PostMapping(value = "/api/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Stream SmartSlot AI answer tokens over Server-Sent Events (SSE) with persistent chat memory")
    public SseEmitter stream(@AuthenticationPrincipal UserPrincipal principal,
                             @Valid @RequestBody ChatRequest request,
                             HttpServletResponse response) {
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache, no-transform");
        return chatbotService.stream(principal.getId(), request.conversationId(), request.question());
    }

    @GetMapping("/api/chat/history")
    @Operation(summary = "Load the logged-in user's saved chatbot conversation history")
    public List<ChatHistoryMessageDto> history(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "default") String conversationId) {
        return chatbotService.getHistory(principal.getId(), conversationId);
    }

    @DeleteMapping("/api/chat/history")
    @Operation(summary = "Clear the logged-in user's saved chatbot memory for a conversation")
    public MessageResponse clearHistory(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(defaultValue = "default") String conversationId) {
        chatbotService.clearHistory(principal.getId(), conversationId);
        return new MessageResponse("Conversation memory cleared.");
    }

    @GetMapping("/api/chat/status")
    @Operation(summary = "Check chatbot status and count of indexed knowledge-base chunks")
    public Map<String, Object> status() {
        return Map.of(
                "enabled", true,
                "indexedChunks", indexerService.getIndexedChunkCount(),
                "source", KnowledgeBaseIndexerService.DOC_SOURCE_NAME
        );
    }

    @PostMapping("/api/admin/chat/reindex")
    @Operation(summary = "Re-chunk USER_HELP_GUIDE.md, regenerate Gemini embeddings, and refresh pgvector")
    public ReindexResponse reindex() {
        return indexerService.reindex();
    }
}
