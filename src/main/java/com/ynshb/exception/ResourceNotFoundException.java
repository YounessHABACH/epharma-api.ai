package com.ynshb.exception;

/**
 * Thrown when a requested resource does not exist.
 */
public class ResourceNotFoundException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message explanation that is safe to show to the client
     */
    public ResourceNotFoundException(String message) {
        super(message);
    }
}
