package com.smartslot.chatbot.dto;

public record ChatSourceDto(
        String section,
        double score,
        String excerpt
) {
}
