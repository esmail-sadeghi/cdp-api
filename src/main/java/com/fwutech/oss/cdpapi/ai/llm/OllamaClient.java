package com.fwutech.oss.cdpapi.ai.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fwutech.oss.cdpapi.ai.config.AiProperties;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpClient;
import java.util.List;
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

    public String chat(String prompt) {
        try {
            AiProperties.Ollama ollama = properties.getOllama();
            AiProperties.Ollama.Options options = ollama.getOptions();

            Map<String, Object> message = Map.of(
                    "role", "user",
                    "content", prompt
            );

            Map<String, Object> modelOptions = Map.of(
                    "temperature", options.getTemperature(),
                    "num_ctx", options.getNumCtx(),
                    "num_predict", options.getNumPredict(),
                    "num_thread", options.getNumThread()
            );

            Map<String, Object> body = Map.of(
                    "model", ollama.getModel(),
                    "messages", List.of(message),
                    "stream", false,
                    "keep_alive", ollama.getKeepAlive(),
                    "options", modelOptions
            );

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

            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException(
                        "Ollama returned HTTP " + response.statusCode()
                );
            }

            JsonNode root = objectMapper.readTree(response.body());
            JsonNode content = root.path("message").path("content");

            if (content.isMissingNode() || content.isNull()) {
                throw new IllegalStateException("Ollama response has no message content");
            }

            return content.asText();

        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Could not communicate with Ollama: " + exception.getMessage(),
                    exception
            );
        }
    }
}