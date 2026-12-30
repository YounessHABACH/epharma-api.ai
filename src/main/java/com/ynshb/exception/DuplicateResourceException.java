package com.ynshb.exception;

/**
 * Thrown when a resource would collide with an existing one.
 */
public class DuplicateResourceException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message explanation that is safe to show to the client
     */
    public DuplicateResourceException(String message) {
        super(message);
    }
}
