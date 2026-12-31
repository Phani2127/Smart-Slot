package com.smartslot.chatbot.config;

import com.smartslot.chatbot.service.PostgresChatMemoryRepository;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "app.chatbot.enabled", havingValue = "true")
public class ChatbotConfig {

    public static final String SYSTEM_PROMPT = """
            You are SmartSlot Assistant, a friendly, accurate, and concise help chatbot for the SmartSlot
            multi-vendor appointment booking platform.

            Rules:
            1. Answer the user's question strictly using the provided SmartSlot documentation context
               and the prior conversation turns for follow-up references.
            2. If the context does not contain the answer, say clearly that you don't have that information
               in the SmartSlot help guide and suggest contacting the shop or platform admin.
            3. Never invent features, prices, discounts, routes, or policies not mentioned in the context.
            4. Give clear step-by-step instructions when explaining how to perform a task.
            5. Always refer to pages by their friendly menu or screen names (e.g., Discover, My Appointments,
               Owner Portal → My Shops, Owner Portal → Receipts, Admin Console → Shops Approval). Never include
               raw URL paths (such as /appointments, /owner/shops, or /admin/shops/:id), HTTP status codes,
               or internal code/enum names in your reply unless the user explicitly asks for them.
            6. Keep responses clear, well-structured, and easy for a brand-new user to follow.
            """;

    @Bean
    public ChatMemory smartSlotChatMemory(
            PostgresChatMemoryRepository memoryRepository,
            @Value("${app.chatbot.memory-max-messages:16}") int maxMessages) {
        return MessageWindowChatMemory.builder()
                .chatMemoryRepository(memoryRepository)
                .maxMessages(Math.max(2, maxMessages))
                .build();
    }

    @Bean
    public ChatClient smartSlotChatClient(ChatClient.Builder builder, ChatMemory smartSlotChatMemory) {
        return builder
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(smartSlotChatMemory).build())
                .build();
    }
}
