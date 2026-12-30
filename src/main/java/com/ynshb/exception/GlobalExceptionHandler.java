package com.ynshb.exception;

import com.ynshb.dto.ErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Turns every exception of the API into an {@link ErrorResponse}. The base class chooses the status
 * of the standard web errors, such as unreadable body, type mismatch, unknown URL, 405 and 415.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Set<String> DUPLICATE_CONSTRAINTS = Set.of("uk_medicines_sku", "uk_medicines_pack");

    private static final String DUPLICATE_BATCH_CONSTRAINT = "uk_medicine_batches_number";

    private static final String UNEXPECTED_ERROR_MESSAGE = "An unexpected error occurred";

    /**
     * Handles a resource that does not exist.
     *
     * @param exception the failure
     * @param request   the failed request
     * @return 404 response
     */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleNotFound(
            ResourceNotFoundException exception, HttpServletRequest request) {
        return respond(HttpStatus.NOT_FOUND, exception.getMessage(), request);
    }

    /**
     * Handles a broken business rule.
     *
     * @param exception the failure
     * @param request   the failed request
     * @return 422 response
     */
    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<ErrorResponse> handleBusinessRule(
            BusinessRuleException exception, HttpServletRequest request) {
        return respond(HttpStatus.UNPROCESSABLE_CONTENT, exception.getMessage(), request);
    }

    /**
     * Handles a duplicate found by the service.
     *
     * @param exception the failure
     * @param request   the failed request
     * @return 409 response
     */
    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ErrorResponse> handleDuplicate(
            DuplicateResourceException exception, HttpServletRequest request) {
        return respond(HttpStatus.CONFLICT, exception.getMessage(), request);
    }

    /**
     * Handles a sort on a property that cannot be sorted on.
     *
     * @param exception the failure
     * @param request   the failed request
     * @return 400 response
     */
    @ExceptionHandler(InvalidSortPropertyException.class)
    public ResponseEntity<ErrorResponse> handleInvalidSort(
            InvalidSortPropertyException exception, HttpServletRequest request) {
        return respond(HttpStatus.BAD_REQUEST, exception.getMessage(), request);
    }

    /**
     * Handles a database constraint failure. Only the unique constraints of a medicine or a batch
     * mean a duplicate, which happens when two simultaneous writes both pass the service check.
     *
     * @param exception the failure
     * @param request   the failed request
     * @return 409 response for a duplicate medicine or batch, otherwise 500
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(
            DataIntegrityViolationException exception, HttpServletRequest request) {
        String constraint = constraintName(exception);
        if (DUPLICATE_CONSTRAINTS.contains(constraint)) {
            return respond(HttpStatus.CONFLICT, "A medicine with the same SKU or pack already exists", request);
        }
        if (DUPLICATE_BATCH_CONSTRAINT.equals(constraint)) {
            return respond(HttpStatus.CONFLICT, "A batch with this number already exists for the medicine", request);
        }
        return handleUnexpected(exception, request);
    }

    /**
     * Handles everything that has no more specific handler. Details go to the log only.
     *
     * @param exception the failure
     * @param request   the failed request
     * @return 500 response with a generic message
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception exception, HttpServletRequest request) {
        log.error("Unexpected error on {} {}", request.getMethod(), request.getRequestURI(), exception);
        return respond(HttpStatus.INTERNAL_SERVER_ERROR, UNEXPECTED_ERROR_MESSAGE, request);
    }

    /**
     * Handles a request body that fails validation, listing every rejected field.
     *
     * @param exception the failure
     * @param headers   headers for the response
     * @param status    status chosen by the base class
     * @param request   the failed request
     * @return 400 response with the field errors
     */
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        List<ErrorResponse.FieldError> fieldErrors = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new ErrorResponse.FieldError(error.getField(), error.getDefaultMessage()))
                .toList();
        ErrorResponse body = errorBody(status, "Validation failed", path(request), fieldErrors);
        return super.handleExceptionInternal(exception, body, jsonHeaders(headers), status, request);
    }

    /**
     * Handles request parameters that fail validation, listing every rejected parameter.
     *
     * @param exception the failure
     * @param headers   headers for the response
     * @param status    status chosen by the base class
     * @param request   the failed request
     * @return 400 response with the field errors, or a generic 500 for an invalid return value
     */
    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(
            HandlerMethodValidationException exception,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        if (status.is5xxServerError()) {
            return super.handleHandlerMethodValidationException(exception, headers, status, request);
        }
        List<ErrorResponse.FieldError> fieldErrors = exception.getParameterValidationResults().stream()
                .flatMap(this::toFieldErrors)
                .toList();
        ErrorResponse body = errorBody(status, "Validation failed", path(request), fieldErrors);
        return super.handleExceptionInternal(exception, body, jsonHeaders(headers), status, request);
    }

    /**
     * Turns the errors of one parameter into field errors.
     *
     * @param result validation result of the parameter
     * @return one field error per broken constraint
     */
    private Stream<ErrorResponse.FieldError> toFieldErrors(ParameterValidationResult result) {
        String parameter = result.getMethodParameter().getParameterName();
        return result.getResolvableErrors().stream()
                .map(error -> new ErrorResponse.FieldError(parameter, error.getDefaultMessage()));
    }

    /**
     * Replaces the body of the standard web errors with an {@link ErrorResponse}.
     *
     * @param exception the failure
     * @param body      body proposed by the base class, possibly null
     * @param headers   headers for the response, such as {@code Allow}
     * @param status    status chosen by the base class
     * @param request   the failed request
     * @return the response, or null if it is already committed
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(
            Exception exception,
            Object body,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request) {
        ErrorResponse error = errorBody(status, clientMessage(exception, body, status), path(request), List.of());
        return super.handleExceptionInternal(exception, error, jsonHeaders(headers), status, request);
    }

    /**
     * Picks the message of a standard web error. Server errors are logged and get a generic message.
     *
     * @param exception the failure
     * @param body      body proposed by the base class, possibly null
     * @param status    status of the response
     * @return a message that is safe to show to the client
     */
    private String clientMessage(Exception exception, Object body, HttpStatusCode status) {
        if (status.is5xxServerError()) {
            log.error("Unexpected error", exception);
            return UNEXPECTED_ERROR_MESSAGE;
        }
        if (exception instanceof NoResourceFoundException) {
            // The default text speaks of static resources, which means nothing to an API client.
            return "No resource at this path";
        }
        Object problem = body == null && exception instanceof org.springframework.web.ErrorResponse standard
                ? standard.getBody()
                : body;
        return problem instanceof ProblemDetail detail && detail.getDetail() != null
                ? detail.getDetail()
                : reasonPhrase(status);
    }

    /**
     * Finds the name of the database constraint behind a failure.
     *
     * @param exception the failure
     * @return the constraint name in lower case, or an empty string if it is unknown
     */
    private String constraintName(DataIntegrityViolationException exception) {
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation && violation.getConstraintName() != null) {
                return violation.getConstraintName().toLowerCase(Locale.ROOT);
            }
        }
        return "";
    }

    /**
     * Builds an error response that is not about particular fields.
     *
     * @param status  status of the response
     * @param message message for the client
     * @param request the failed request
     * @return the response
     */
    private ResponseEntity<ErrorResponse> respond(HttpStatus status, String message, HttpServletRequest request) {
        ErrorResponse body = errorBody(status, message, request.getRequestURI(), List.of());
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    /**
     * Builds the body of an error.
     *
     * @param status      status of the response
     * @param message     message for the client
     * @param path        path of the failed request
     * @param fieldErrors rejected fields, possibly empty
     * @return the body
     */
    private ErrorResponse errorBody(
            HttpStatusCode status, String message, String path, List<ErrorResponse.FieldError> fieldErrors) {
        return new ErrorResponse(Instant.now(), status.value(), reasonPhrase(status), message, path, fieldErrors);
    }

    /**
     * Returns the standard name of a status.
     *
     * @param status the status
     * @return its reason phrase, or the number if it has none
     */
    private String reasonPhrase(HttpStatusCode status) {
        HttpStatus known = HttpStatus.resolve(status.value());
        return known == null ? String.valueOf(status.value()) : known.getReasonPhrase();
    }

    /**
     * Copies headers and forces JSON, so that the error body is written whatever the client accepts.
     *
     * @param headers headers proposed by the base class
     * @return a copy with the JSON content type
     */
    private HttpHeaders jsonHeaders(HttpHeaders headers) {
        HttpHeaders json = new HttpHeaders();
        json.putAll(headers);
        json.setContentType(MediaType.APPLICATION_JSON);
        return json;
    }

    /**
     * Reads the path of the failed request.
     *
     * @param request the failed request
     * @return the request URI without the query string
     */
    private String path(WebRequest request) {
        return ((ServletWebRequest) request).getRequest().getRequestURI();
    }
}
