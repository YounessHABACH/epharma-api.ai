package com.ynshb.exception;

/**
 * Thrown when a list is asked to sort on a property that cannot be sorted on.
 */
public class InvalidSortPropertyException extends RuntimeException {

    /**
     * Creates the exception.
     *
     * @param message explanation that is safe to show to the client
     */
    public InvalidSortPropertyException(String message) {
        super(message);
    }
}
