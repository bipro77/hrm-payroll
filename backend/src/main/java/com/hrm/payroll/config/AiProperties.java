package com.hrm.payroll.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * Settings of the AI features (app.ai.*). The model is called only when {@code enabled} is true and
 * an API key is set; otherwise every feature answers with text written by the application itself.
 */
@Validated
@ConfigurationProperties("app.ai")
public record AiProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("") String apiKey,
        @DefaultValue("gemini-3.5-flash-lite") @NotBlank String model,
        @DefaultValue("https://generativelanguage.googleapis.com") @NotBlank String baseUrl,
        @DefaultValue("15s") @NotNull Duration timeout,
        @DefaultValue("20") @Min(1) int userHourlyLimit,
        @DefaultValue("200") @Min(1) int dailyLimit) {

    public boolean isUsable() {
        return enabled && !apiKey.isBlank();
    }

    /** The record's default toString would print the API key. */
    @Override
    public String toString() {
        return "AiProperties[enabled=" + enabled + ", model=" + model + "]";
    }
}
