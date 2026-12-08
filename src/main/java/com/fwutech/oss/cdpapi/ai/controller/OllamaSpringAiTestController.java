package com.fwutech.oss.cdpapi.ai.controller;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/ai/test")
public class OllamaSpringAiTestController {

    private final ChatModel chatModel;

    public OllamaSpringAiTestController(ChatModel chatModel) {
        this.chatModel = chatModel;
    }

    @PostMapping("/ollama")
    public Map<String, String> testOllama(
            @RequestBody Map<String, String> request) {

        String message = request.getOrDefault(
                "message", "Reply with OK"
        );

        String answer = chatModel.call(message);

        return Map.of("answer", answer);
    }
}