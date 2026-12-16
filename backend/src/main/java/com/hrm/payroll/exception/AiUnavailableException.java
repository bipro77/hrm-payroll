package com.hrm.payroll.exception;

/** An AI feature that has no fallback of its own could not be used just now. */
public class AiUnavailableException extends RuntimeException {

    public AiUnavailableException(String message) {
        super(message);
    }
}
