package com.smartslot.chatbot.dto;

public record ReindexResponse(
        int chunksIndexed,
        String source
) {
}
