package com.bedrock.learning;

import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration
public class OllamaConfig {

    @Bean
    public OllamaApi ollamaApi(
            @Value("${spring.ai.ollama.base-url:https://ollama.com}") String baseUrl,
            @Value("${app.ollama-api-key:}") String apiKey) {
        RestClient.Builder restClientBuilder = RestClient.builder()
                .defaultHeader("Authorization", "Bearer " + apiKey);
        return OllamaApi.builder()
                .baseUrl(baseUrl)
                .restClientBuilder(restClientBuilder)
                .build();
    }
}