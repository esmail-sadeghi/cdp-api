package com.fwutech.oss.cdpapi.ai.context;

import com.fwutech.oss.cdpapi.ai.intent.InQueryIntent;

import java.time.LocalDateTime;
import java.util.List;

public record ConversationState(
        Status status,
        InQueryIntent.Metric metric,
        List<InQueryIntent.PeriodRange> periods,
        String trunk,
        Integer minDurationSeconds,
        LocalDateTime updatedAt
) {

    public ConversationState {
        periods = periods == null ? List.of() : List.copyOf(periods);
        updatedAt = updatedAt == null
                ? LocalDateTime.now()
                : updatedAt;
    }

    public enum Status {
        NEW,
        WAITING_FOR_METRIC,
        WAITING_FOR_PERIOD,
        WAITING_FOR_CONFIRMATION,
        EXECUTING,
        COMPLETED
    }

    public static ConversationState newState() {
        return new ConversationState(
                Status.NEW,
                null,
                List.of(),
                null,
                null,
                LocalDateTime.now()
        );
    }
}
