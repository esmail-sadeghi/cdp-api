package com.fwutech.oss.cdpapi.ai.controller;

import com.fwutech.oss.cdpapi.ai.dto.AiChatRequest;
import com.fwutech.oss.cdpapi.ai.dto.AiChatResponse;
import com.fwutech.oss.cdpapi.ai.service.AiChatService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ai")
public class AiChatController {

    private final AiChatService aiChatService;

    public AiChatController(AiChatService aiChatService) {
        this.aiChatService = aiChatService;
    }

    @PostMapping("/chat")
    public ResponseEntity<AiChatResponse> chat(
            @Valid @RequestBody AiChatRequest request) {
        return ResponseEntity.ok(aiChatService.chat(request));
    }
}