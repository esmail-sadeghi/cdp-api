
package com.fwutech.oss.cdpapi.ai.conversation;

import java.util.List;

public record ConversationDecision(
        Action action,
        MessageType messageType,
        String response,
        List<String> missingFields
) {

    public enum Action {
        ANSWER,
        ASK_CLARIFICATION,
        GUIDE,
        EXECUTE_QUERY
    }

    public enum MessageType {
        GREETING,
        THANKS,
        FAREWELL,
        GENERAL,
        GUIDANCE,
        CDR_QUERY,
        MIXED,
        FOLLOW_UP,
        UNSUPPORTED
    }

    public ConversationDecision {
        missingFields = missingFields == null
                ? List.of()
                : List.copyOf(missingFields);
    }
}
