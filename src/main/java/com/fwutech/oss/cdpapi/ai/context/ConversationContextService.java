
package com.fwutech.oss.cdpapi.ai.context;

import com.fwutech.oss.cdpapi.ai.model.AiMessage;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ConversationContextService {

    private static final int MAX_MESSAGES = 10;

    private final Map<String, List<AiMessage>> conversations =
            new ConcurrentHashMap<>();

    public String getOrCreateConversationId(String conversationId) {

        if (conversationId != null && !conversationId.isBlank()) {
            return conversationId;
        }

        return UUID.randomUUID().toString();
    }

    public List<AiMessage> getHistory(String conversationId) {

        List<AiMessage> messages = conversations.get(conversationId);

        if (messages == null) {
            return List.of();
        }

        synchronized (messages) {
            return new ArrayList<>(messages);
        }
    }

    public void addMessage(
            String conversationId,
            String role,
            String content) {

        List<AiMessage> messages =
                conversations.computeIfAbsent(
                        conversationId,
                        key -> new ArrayList<>()
                );

        synchronized (messages) {

            messages.add(
                    new AiMessage(
                            role,
                            content,
                            LocalDateTime.now()
                    )
            );

            while (messages.size() > MAX_MESSAGES) {
                messages.remove(0);
            }
        }
    }
}
