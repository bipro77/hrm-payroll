package com.hrm.payroll.exception;

import lombok.Getter;

/** Sign-in is locked for this address; carries how long the caller has to wait. */
@Getter
public class TooManyLoginAttemptsException extends RuntimeException {

    private final long retryAfterSeconds;

    public TooManyLoginAttemptsException(long retryAfterSeconds) {
        super("Too many login attempts — please try again later");
        this.retryAfterSeconds = retryAfterSeconds;
    }
}
