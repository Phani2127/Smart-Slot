package com.smartslot.chatbot.dto;

public record ChatHistoryMessageDto(
        String role,
        String text
) {
}
