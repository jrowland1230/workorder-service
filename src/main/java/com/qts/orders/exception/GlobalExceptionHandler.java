package com.qts.orders.exception;

import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.util.stream.Collectors;

/** Converts expected API failures into consistent RFC 9457 problem responses. */
@RestControllerAdvice
public class GlobalExceptionHandler {
    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Maps missing resources to 404. */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException exception) {
        LOGGER.debug("API request referenced a missing resource");
        return problem(HttpStatus.NOT_FOUND, exception.getMessage(), "Resource not found");
    }

    /** Maps invalid lifecycle actions, uniqueness conflicts and stale writes to 409. */
    @ExceptionHandler({BusinessConflictException.class,
        ObjectOptimisticLockingFailureException.class,
        OptimisticLockException.class,
        DataIntegrityViolationException.class})
    public ProblemDetail handleConflict(Exception exception) {
        String detail = exception instanceof BusinessConflictException ? exception.getMessage() :
            "The resource changed or conflicts with existing data; reload and retry";
        LOGGER.warn("API request could not be applied because of a business, concurrency, or database constraint conflict");
        return problem(HttpStatus.CONFLICT, detail, "Conflict");
    }

    /** Maps bean validation errors to 400 with field-level messages. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException exception) {
        String detail = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage()).collect(Collectors.joining("; "));
        LOGGER.debug("API request failed validation on {} field(s)", exception.getBindingResult().getFieldErrorCount());
        return problem(HttpStatus.BAD_REQUEST, detail, "Validation failed");
    }

    /** Preserves framework-defined client errors and logs unexpected failures with a stack trace. */
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception exception, HttpServletRequest request) {
        if (exception instanceof ErrorResponse errorResponse && errorResponse.getStatusCode().is4xxClientError()) {
            LOGGER.debug("API request rejected with HTTP {} for {} {}", errorResponse.getStatusCode().value(), request.getMethod(), request.getRequestURI());
            return errorResponse.getBody();
        }
        LOGGER.error("Unhandled exception while processing {} {}", request.getMethod(), request.getRequestURI(), exception);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred", "Internal Server Error");
    }

    /** Builds a problem response with the selected status and short title. */
    private ProblemDetail problem(HttpStatus status, String detail, String title) {
        ProblemDetail response = ProblemDetail.forStatusAndDetail(status, detail);
        response.setTitle(title);
        response.setType(URI.create("about:blank"));
        return response;
    }
}
