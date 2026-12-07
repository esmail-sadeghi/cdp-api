package com.fwutech.oss.cdpapi.ai.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.http.HttpClient;

@Configuration
@EnableConfigurationProperties(AiProperties.class)
public class OllamaConfig {

    @Bean
    public HttpClient ollamaHttpClient(AiProperties properties) {
        return HttpClient.newBuilder()
                .connectTimeout(properties.getOllama().getConnectTimeout())
                .version(HttpClient.Version.HTTP_1_1)
                .build();
    }
}