package com.hrm.payroll.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.hrm.payroll.config.AiProperties;
import com.hrm.payroll.service.AiTextGenerator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Google Gemini through its generateContent REST endpoint. */
@Slf4j
@Service
@EnableConfigurationProperties(AiProperties.class)
public class GeminiTextGenerator implements AiTextGenerator {

    /** Covers the model's thinking as well as the few sentences it writes. */
    private static final int MAX_OUTPUT_TOKENS = 1024;

    private final AiProperties properties;
    private final RestClient restClient;

    @Autowired
    public GeminiTextGenerator(AiProperties properties, RestClient.Builder builder) {
        this(properties, builder.requestFactory(requestFactory(properties)), true);
    }

    /** For tests, which bind a mock server to the builder and must keep its request factory. */
    GeminiTextGenerator(AiProperties properties, RestClient.Builder builder, boolean ready) {
        this.properties = properties;
        this.restClient = builder.baseUrl(properties.baseUrl()).build();
    }

    private static SimpleClientHttpRequestFactory requestFactory(AiProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(properties.timeout());
        factory.setReadTimeout(properties.timeout());
        return factory;
    }

    @Override
    public boolean isAvailable() {
        return properties.isUsable();
    }

    @Override
    public String modelId() {
        return properties.model();
    }

    @Override
    public Optional<String> generate(String instruction, String input) {
        if (!isAvailable()) {
            return Optional.empty();
        }
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", instruction))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", input)))),
                "generationConfig", Map.of(
                        "maxOutputTokens", MAX_OUTPUT_TOKENS,
                        "thinkingConfig", Map.of("thinkingLevel", "LOW")));
        try {
            JsonNode response = restClient.post()
                    .uri("/v1beta/models/{model}:generateContent", properties.model())
                    // A header, not the ?key= parameter, so the key never appears in a logged URL.
                    .header("x-goog-api-key", properties.apiKey())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(JsonNode.class);
            return textOf(response);
        } catch (RestClientResponseException e) {
            log.warn("Gemini request failed with HTTP {}", e.getStatusCode().value());
            return Optional.empty();
        } catch (RestClientException e) {
            log.warn("Gemini request failed: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    /** Only a finished answer counts: a cut-off or blocked one must not reach a payslip. */
    private Optional<String> textOf(JsonNode response) {
        if (response == null) {
            return Optional.empty();
        }
        JsonNode candidate = response.path("candidates").path(0);
        String finishReason = candidate.path("finishReason").asText();
        if (!"STOP".equals(finishReason)) {
            log.warn("Gemini gave no complete answer (finishReason={})", finishReason);
            return Optional.empty();
        }
        StringBuilder text = new StringBuilder();
        for (JsonNode part : candidate.path("content").path("parts")) {
            if (!part.path("thought").asBoolean(false)) {
                text.append(part.path("text").asText());
            }
        }
        return Optional.of(text.toString().strip()).filter(answer -> !answer.isEmpty());
    }
}
