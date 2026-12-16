package com.hrm.payroll.service;

import java.util.Optional;

/** A language model that writes text. Features depend on this, not on a particular provider. */
public interface AiTextGenerator {

    /** False when no model is configured, so callers can skip limits and go straight to their fallback. */
    boolean isAvailable();

    /** The model's answer, or empty when it could not give a complete one. Never throws for provider errors. */
    Optional<String> generate(String instruction, String input);

    /** Like {@link #generate}, but asks for the answer as JSON. The caller still has to validate it. */
    Optional<String> generateJson(String instruction, String input);

    /** Identifies the model, so that cached answers are not reused after it changes. */
    String modelId();
}
