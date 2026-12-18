package com.fwutech.oss.cdpapi.ai.dto;

import jakarta.validation.constraints.NotBlank;

public record AiChatRequest(
        String conversationId,
        @NotBlank(message = "message is required")
        String message
) {}