package com.smartslot.chatbot.dto;

import java.util.List;

public record ChatResponse(
        String answer,
        List<ChatSourceDto> sources
) {
}
