package com.fwutech.oss.cdpapi.ai.model;

import java.time.LocalDateTime;

public record AiConversation(
        String conversationId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
 ) {}
