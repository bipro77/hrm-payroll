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
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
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

    /**
     * A 503 means Gemini is briefly overloaded and one more try often works. Only a quick 503 is retried:
     * after a slow one, a second wait could outlast the browser's own 15 second timeout.
     */
    private static final Duration RETRY_WINDOW = Duration.ofSeconds(3);
    private static final Duration RETRY_PAUSE = Duration.ofMillis(500);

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
        return call(instruction, input, "text/plain");
    }

    @Override
    public Optional<String> generateJson(String instruction, String input) {
        return call(instruction, input, "application/json");
    }

    private Optional<String> call(String instruction, String input, String responseType) {
        if (!isAvailable()) {
            return Optional.empty();
        }
        Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", instruction))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", input)))),
                "generationConfig", Map.of(
                        "maxOutputTokens", MAX_OUTPUT_TOKENS,
                        "responseMimeType", responseType,
                        "thinkingConfig", Map.of("thinkingLevel", "LOW")));
        try {
            return textOf(sendRetryingOnce(body));
        } catch (RestClientResponseException e) {
            log.warn("Gemini request failed with HTTP {}", e.getStatusCode().value());
            return Optional.empty();
        } catch (RestClientException e) {
            log.warn("Gemini request failed: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    private JsonNode sendRetryingOnce(Map<String, Object> body) {
        long started = System.nanoTime();
        try {
            return send(body);
        } catch (HttpServerErrorException.ServiceUnavailable e) {
            if (System.nanoTime() - started > RETRY_WINDOW.toNanos() || !pause()) {
                throw e;
            }
            log.info("Gemini answered 503, trying once more");
            return send(body);
        }
    }

    private JsonNode send(Map<String, Object> body) {
        return restClient.post()
                .uri("/v1beta/models/{model}:generateContent", properties.model())
                // A header, not the ?key= parameter, so the key never appears in a logged URL.
                .header("x-goog-api-key", properties.apiKey())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
    }

    /** False when the thread was interrupted, in which case nothing more should be sent. */
    private static boolean pause() {
        try {
            Thread.sleep(RETRY_PAUSE.toMillis());
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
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
