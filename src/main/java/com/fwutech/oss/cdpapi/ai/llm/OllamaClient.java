package com.fwutech.oss.cdpapi.ai.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fwutech.oss.cdpapi.ai.config.AiProperties;
import com.fwutech.oss.cdpapi.ai.model.AiMessage;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpClient;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class OllamaClient {

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final AiProperties properties;

    public OllamaClient(
            HttpClient ollamaHttpClient,
            ObjectMapper objectMapper,
            AiProperties properties) {
        this.httpClient = ollamaHttpClient;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    // حفظ متد قبلی برای سازگاری با کدهای موجود
    public String chat(String prompt) {
        return chat(null, List.of(), prompt);
    }

    // ارسال System Prompt، تاریخچه و پیام جدید به Ollama
    public String chat(
            String systemPrompt,
            List<AiMessage> history,
            String userMessage) {

        try {
            AiProperties.Ollama ollama = properties.getOllama();
            AiProperties.Ollama.Options options = ollama.getOptions();

            List<Map<String, String>> messages = new ArrayList<>();

            if (systemPrompt != null && !systemPrompt.isBlank()) {
                messages.add(createMessage("system", systemPrompt));
            }

            if (history != null) {
                for (AiMessage item : history) {
                    if (item == null
                            || item.role() == null
                            || item.content() == null
                            || item.content().isBlank()) {
                        continue;
                    }

                    String role = item.role().trim().toLowerCase(Locale.ROOT);

                    if ("user".equals(role) || "assistant".equals(role)) {
                        messages.add(createMessage(role, item.content()));
                    }
                }
            }

            if (userMessage == null || userMessage.isBlank()) {
                throw new IllegalArgumentException(
                        "User message must not be blank"
                );
            }

            messages.add(createMessage("user", userMessage));

            Map<String, Object> modelOptions = new LinkedHashMap<>();
            modelOptions.put("temperature", options.getTemperature());
            modelOptions.put("num_ctx", options.getNumCtx());
            modelOptions.put("num_predict", options.getNumPredict());
            modelOptions.put("num_thread", options.getNumThread());

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", ollama.getModel());
            body.put("messages", messages);
            body.put("stream", false);
            body.put("keep_alive", ollama.getKeepAlive());
            body.put("options", modelOptions);

            String json = objectMapper.writeValueAsString(body);

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(ollama.getBaseUrl() + "/api/chat"))
                    .timeout(ollama.getRequestTimeout())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            HttpResponse<String> response = httpClient.send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
            );

            if (response.statusCode() < 200
                    || response.statusCode() >= 300) {
                throw new IllegalStateException(
                        "Ollama returned HTTP " + response.statusCode()
                );
            }

            JsonNode root = objectMapper.readTree(response.body());
            JsonNode content = root.path("message").path("content");

            if (content.isMissingNode() || content.isNull()) {
                throw new IllegalStateException(
                        "Ollama response has no message content"
                );
            }

            return content.asText();

        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Could not communicate with Ollama: "
                            + exception.getMessage(),
                    exception
            );
        }
    }

    private Map<String, String> createMessage(
            String role,
            String content) {

        Map<String, String> message = new LinkedHashMap<>();
        message.put("role", role);
        message.put("content", content);
        return message;
    }
}