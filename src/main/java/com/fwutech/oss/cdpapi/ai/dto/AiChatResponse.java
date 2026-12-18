package com.fwutech.oss.cdpapi.ai.dto;

public record AiChatResponse(
        String conversationId,
        String answer,
        String source
) {}