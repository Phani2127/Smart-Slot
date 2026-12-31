package com.smartslot.chatbot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatRequest(
        @NotBlank(message = "Question must not be empty")
        @Size(max = 1000, message = "Question must be 1000 characters or fewer")
        String question,
        @Size(max = 64, message = "Conversation ID must be 64 characters or fewer")
        String conversationId
) {
}
