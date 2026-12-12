package com.fwutech.oss.cdpapi.ai.context;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ConversationStateService {

    private static final Duration STATE_TTL = Duration.ofMinutes(30);

    private final Map<String, ConversationState> states =
            new ConcurrentHashMap<>();

    public Optional<ConversationState> getState(String conversationId) {

        if (conversationId == null || conversationId.isBlank()) {
            return Optional.empty();
        }

        ConversationState state = states.get(conversationId);

        if (state == null) {
            return Optional.empty();
        }

        if (isExpired(state)) {
            states.remove(conversationId, state);
            return Optional.empty();
        }

        return Optional.of(state);
    }

    public ConversationState getOrCreate(String conversationId) {

        if (conversationId == null || conversationId.isBlank()) {
            throw new IllegalArgumentException(
                    "Conversation ID is required."
            );
        }

        return getState(conversationId)
                .orElseGet(() -> {
                    ConversationState state =
                            ConversationState.newState();

                    states.put(conversationId, state);
                    return state;
                });
    }

    public void save(
            String conversationId,
            ConversationState state) {

        if (conversationId == null || conversationId.isBlank()) {
            throw new IllegalArgumentException(
                    "Conversation ID is required."
            );
        }

        if (state == null) {
            throw new IllegalArgumentException(
                    "Conversation state is required."
            );
        }

        ConversationState updated = new ConversationState(
                state.status(),
                state.metric(),
                state.periods(),
                state.trunk(),
                state.minDurationSeconds(),
                LocalDateTime.now()
        );

        states.put(conversationId, updated);
    }

    public void updateStatus(
            String conversationId,
            ConversationState.Status status) {

        ConversationState current = getOrCreate(conversationId);

        save(
                conversationId,
                new ConversationState(
                        status,
                        current.metric(),
                        current.periods(),
                        current.trunk(),
                        current.minDurationSeconds(),
                        LocalDateTime.now()
                )
        );
    }

    public void clear(String conversationId) {

        if (conversationId != null && !conversationId.isBlank()) {
            states.remove(conversationId);
        }
    }

    public int getActiveConversationCount() {

        cleanupExpiredStates();
        return states.size();
    }

    private boolean isExpired(ConversationState state) {

        return state.updatedAt() == null
                || state.updatedAt().plus(STATE_TTL)
                .isBefore(LocalDateTime.now());
    }

    private void cleanupExpiredStates() {

        LocalDateTime expirationTime =
                LocalDateTime.now().minus(STATE_TTL);

        states.entrySet().removeIf(entry -> {
            ConversationState state = entry.getValue();

            return state.updatedAt() == null
                    || state.updatedAt().isBefore(expirationTime);
        });
    }
}
