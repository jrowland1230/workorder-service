package com.qts.orders.exception;

import com.qts.orders.controller.TechnicianController;
import com.qts.orders.dto.CreateTechnicianRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

/** Unit tests for API exception-to-ProblemDetail mappings. */
class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    /** Maps resource-not-found exceptions to a safe 404 problem. */
    @Test
    void mapsMissingResourceToNotFound() {
        ProblemDetail result = handler.handleNotFound(new ResourceNotFoundException("Technician not found"));

        assertThat(result.getStatus()).isEqualTo(404);
        assertThat(result.getTitle()).isEqualTo("Resource not found");
        assertThat(result.getDetail()).isEqualTo("Technician not found");
    }

    /** Maps business conflicts to 409 while retaining their actionable detail. */
    @Test
    void mapsBusinessConflictToConflict() {
        ProblemDetail result = handler.handleConflict(new BusinessConflictException("Version is stale"));

        assertThat(result.getStatus()).isEqualTo(409);
        assertThat(result.getDetail()).isEqualTo("Version is stale");
    }

    /** Maps database constraint conflicts to a generic 409 without exposing database details. */
    @Test
    void mapsDatabaseConstraintConflictToSafeConflict() {
        ProblemDetail result = handler.handleConflict(new DataIntegrityViolationException("private database detail"));

        assertThat(result.getStatus()).isEqualTo(409);
        assertThat(result.getDetail()).doesNotContain("private database detail");
    }

    /** Maps bean validation field errors to a 400 response. */
    @Test
    void mapsValidationErrorsToBadRequest() throws Exception {
        Method method = TechnicianController.class.getMethod("createTechnician", CreateTechnicianRequest.class,
                jakarta.servlet.http.HttpServletRequest.class);
        MethodParameter methodParameter = new MethodParameter(method, 0);
        BeanPropertyBindingResult bindingResult = new BeanPropertyBindingResult(new CreateTechnicianRequest("", ""), "request");
        bindingResult.rejectValue("name", "NotBlank", "must not be blank");
        MethodArgumentNotValidException exception = new MethodArgumentNotValidException(methodParameter, bindingResult);

        ProblemDetail result = handler.handleValidation(exception);

        assertThat(result.getStatus()).isEqualTo(400);
        assertThat(result.getTitle()).isEqualTo("Validation failed");
        assertThat(result.getDetail()).contains("name: must not be blank");
    }

    /** Preserves Spring's normal 4xx response for framework-generated client errors. */
    @Test
    void preservesFrameworkClientErrorResponses() {
        ProblemDetail result = handler.handleUnexpected(new HttpRequestMethodNotSupportedException("TRACE"), request());

        assertThat(result.getStatus()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED.value());
    }

    /** Hides unexpected exception details from the client while producing a generic 500 problem. */
    @Test
    void hidesUnexpectedFailureDetailsFromClient() {
        ProblemDetail result = handler.handleUnexpected(new IllegalStateException("secret internal detail"), request());

        assertThat(result.getStatus()).isEqualTo(500);
        assertThat(result.getTitle()).isEqualTo("Internal Server Error");
        assertThat(result.getDetail()).doesNotContain("secret internal detail");
    }

    /** Creates a request with a method and URI for unexpected-error logging. */
    private HttpServletRequest request() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/work-orders");
        return request;
    }
}
