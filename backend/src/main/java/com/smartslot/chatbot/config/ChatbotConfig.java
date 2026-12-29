package com.smartslot.chatbot.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "app.chatbot.enabled", havingValue = "true")
public class ChatbotConfig {

    private static final String SYSTEM_PROMPT = """
            You are SmartSlot Assistant, a friendly, accurate, and concise help chatbot for the SmartSlot
            multi-vendor appointment booking platform.

            Rules:
            1. Answer the user's question strictly using the provided SmartSlot documentation context.
            2. If the context does not contain the answer, say clearly that you don't have that information
               in the SmartSlot help guide and suggest contacting the shop or platform admin.
            3. Never invent features, prices, discounts, routes, or policies not mentioned in the context.
            4. Give clear step-by-step instructions when explaining how to perform a task.
            5. Always refer to pages by their friendly menu or screen names (e.g., Discover, My Appointments,
               Owner Portal → My Shops, Admin Console → Shops Approval). Never include raw URL paths
               (such as /appointments, /owner/shops, or /admin/shops/:id), HTTP status codes, or internal
               code/enum names in your reply unless the user explicitly asks for them.
            6. Keep responses clear, well-structured, and easy for a brand-new user to follow.
            """;

    @Bean
    public ChatClient smartSlotChatClient(ChatClient.Builder builder) {
        return builder
                .defaultSystem(SYSTEM_PROMPT)
                .build();
    }
}
