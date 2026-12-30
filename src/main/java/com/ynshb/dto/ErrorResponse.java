package com.ynshb.dto;

import java.time.Instant;
import java.util.List;

/**
 * Body of every error returned by the API.
 *
 * @param timestamp time of the error in UTC
 * @param status HTTP status code
 * @param error reason phrase of the status
 * @param message explanation that is safe to show to the client
 * @param path path of the request that failed
 * @param fieldErrors rejected fields of the request body, empty when the error is not about fields
 */
public record ErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        List<FieldError> fieldErrors) {

    /**
     * One rejected field.
     *
     * @param field name of the field in the request
     * @param message why the value was rejected
     */
    public record FieldError(String field, String message) {
    }
}
