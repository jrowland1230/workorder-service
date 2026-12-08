package com.qts.orders.exception;

import jakarta.persistence.OptimisticLockException;
import java.net.URI;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Converts expected API failures into consistent RFC 9457 problem responses. */
@RestControllerAdvice
public class GlobalExceptionHandler {
    /** Maps missing resources to 404. */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ProblemDetail handleNotFound(ResourceNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, exception.getMessage(), "Resource not found");
    }

    /** Maps invalid lifecycle actions, uniqueness conflicts and stale writes to 409. */
    @ExceptionHandler({BusinessConflictException.class, ObjectOptimisticLockingFailureException.class, OptimisticLockException.class, DataIntegrityViolationException.class})
    public ProblemDetail handleConflict(Exception exception) {
        String detail = exception instanceof BusinessConflictException ? exception.getMessage() : "The resource changed or conflicts with existing data; reload and retry";
        return problem(HttpStatus.CONFLICT, detail, "Conflict");
    }

    /** Maps bean validation errors to 400 with field-level messages. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail handleValidation(MethodArgumentNotValidException exception) {
        String detail = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage()).collect(Collectors.joining("; "));
        return problem(HttpStatus.BAD_REQUEST, detail, "Validation failed");
    }

    /** Builds a problem response with the selected status and short title. */
    private ProblemDetail problem(HttpStatus status, String detail, String title) {
        ProblemDetail response = ProblemDetail.forStatusAndDetail(status, detail);
        response.setTitle(title);
        response.setType(URI.create("about:blank"));
        return response;
    }
}
