package com.fwutech.oss.cdpapi.ai.conversation;

import com.fwutech.oss.cdpapi.ai.intent.InQueryIntent;

import java.util.List;

public record AiUnderstanding(
        ConversationDecision.Action action,
        ConversationDecision.MessageType messageType,
        String response,
        List<String> missingFields,
        InQueryIntent.Metric metric,
        Integer year,
        Integer month,
        String network,
        String trunk,
        Integer minDurationMinutes
) {
    public AiUnderstanding {
        missingFields = missingFields == null
                ? List.of()
                : List.copyOf(missingFields);
    }
}
