package com.qts.orders.controller;

import com.qts.orders.dto.CreateTechnicianRequest;
import com.qts.orders.dto.TechnicianResponse;
import com.qts.orders.exception.ResourceNotFoundException;
import com.qts.orders.service.TechnicianService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests for technician endpoint delegation and service error propagation. */
@ExtendWith(MockitoExtension.class)
class TechnicianControllerTest {
    @Mock private TechnicianService technicianService;
    @InjectMocks private TechnicianController technicianController;

    /** Returns the created technician and forwards the validated request to the service. */
    @Test
    void createsTechnician() {
        CreateTechnicianRequest request = new CreateTechnicianRequest("Morgan", "morgan@example.test");
        TechnicianResponse expected = technicianResponse();
        when(technicianService.createTechnician(request)).thenReturn(expected);

        assertThat(technicianController.createTechnician(request, servletRequest())).isEqualTo(expected);

        verify(technicianService).createTechnician(request);
    }

    /** Lets technician creation conflicts propagate to the shared REST exception handler. */
    @Test
    void propagatesTechnicianCreationFailure() {
        CreateTechnicianRequest request = new CreateTechnicianRequest("Morgan", "morgan@example.test");
        RuntimeException conflict = new IllegalStateException("Email already exists");
        when(technicianService.createTechnician(request)).thenThrow(conflict);

        assertThatThrownBy(() -> technicianController.createTechnician(request, servletRequest()))
                .isSameAs(conflict);
    }

    /** Returns the active technician collection supplied by the service. */
    @Test
    void listsActiveTechnicians() {
        List<TechnicianResponse> expected = List.of(technicianResponse());
        when(technicianService.findActiveTechnicians()).thenReturn(expected);

        assertThat(technicianController.findActiveTechnicians(servletRequest())).isSameAs(expected);
    }

    /** Lets directory lookup failures propagate without changing their domain meaning. */
    @Test
    void propagatesActiveTechnicianListFailure() {
        RuntimeException failure = new IllegalStateException("Directory unavailable");
        when(technicianService.findActiveTechnicians()).thenThrow(failure);

        assertThatThrownBy(() -> technicianController.findActiveTechnicians(servletRequest())).isSameAs(failure);
    }

    /** Returns a technician selected by its UUID. */
    @Test
    void getsTechnician() {
        UUID technicianId = UUID.randomUUID();
        TechnicianResponse expected = technicianResponse();
        when(technicianService.getTechnician(technicianId)).thenReturn(expected);

        assertThat(technicianController.getTechnician(technicianId, servletRequest())).isEqualTo(expected);
    }

    /** Preserves the not-found exception for the global handler to convert to HTTP 404. */
    @Test
    void propagatesMissingTechnicianFailure() {
        UUID technicianId = UUID.randomUUID();
        ResourceNotFoundException missing = new ResourceNotFoundException("Technician not found");
        when(technicianService.getTechnician(technicianId)).thenThrow(missing);

        assertThatThrownBy(() -> technicianController.getTechnician(technicianId, servletRequest()))
                .isSameAs(missing);
    }

    /** Creates a consistent response value for controller assertions. */
    private TechnicianResponse technicianResponse() {
        return new TechnicianResponse(UUID.randomUUID(), "Morgan", "morgan@example.test", true, Instant.now());
    }

    /** Supplies the request URI consumed by the controller's request logger. */
    private MockHttpServletRequest servletRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/technicians");
        return request;
    }
}
