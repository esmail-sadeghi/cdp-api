package com.fwutech.oss.cdpapi.ai.model;

import java.time.LocalDateTime;

public record AiMessage(
        String role,
        String content,
        LocalDateTime createdAt
 ) {}
