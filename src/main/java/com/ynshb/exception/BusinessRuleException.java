package com.ynshb.exception;

/**
 * Thrown when a well-formed request breaks a business rule.
 */
public class BusinessRuleException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message explanation that is safe to show to the client
     */
    public BusinessRuleException(String message) {
        super(message);
    }
}
