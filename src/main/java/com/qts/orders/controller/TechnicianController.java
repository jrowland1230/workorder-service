package com.qts.orders.controller;

import com.qts.orders.dto.CreateTechnicianRequest;
import com.qts.orders.dto.TechnicianResponse;
import com.qts.orders.service.TechnicianService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** REST endpoints for technician records. */
@RestController
@RequestMapping("/api/v1/technicians")
@Tag(name = "Technicians", description = "Technician directory operations")
public class TechnicianController {
    private static final Logger LOGGER = LoggerFactory.getLogger(TechnicianController.class);
    private final TechnicianService technicianService;

    /** Injects the technician application service. */
    public TechnicianController(TechnicianService technicianService) {
        this.technicianService = technicianService;
    }

    /** Creates a technician profile. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a technician")
    @ApiResponses({@ApiResponse(responseCode = "201", description = "Technician created"),
        @ApiResponse(responseCode = "400", description = "Invalid request"),
        @ApiResponse(responseCode = "409", description = "Email already exists")})
    public TechnicianResponse createTechnician(@Valid @RequestBody CreateTechnicianRequest request,
                                               @Parameter(hidden = true) HttpServletRequest servletRequest) {
        logRequest("createTechnician", servletRequest, "nameProvided=" + (request.name() != null)
                + ", emailProvided=" + (request.email() != null));
        return technicianService.createTechnician(request);
    }

    /** Lists active technicians. */
    @GetMapping
    @Operation(summary = "List active technicians")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Active technicians")})
    public List<TechnicianResponse> findActiveTechnicians(@Parameter(hidden = true) HttpServletRequest servletRequest) {
        logRequest("findActiveTechnicians", servletRequest, "none");
        return technicianService.findActiveTechnicians();
    }

    /** Gets a technician by UUID. */
    @GetMapping("/{technicianId}")
    @Operation(summary = "Get a technician")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Technician found"),
        @ApiResponse(responseCode = "404", description = "Technician not found")})
    public TechnicianResponse getTechnician(@Parameter(description = "Technician UUID") @PathVariable UUID technicianId,
                                            @Parameter(hidden = true) HttpServletRequest servletRequest) {
        logRequest("getTechnician", servletRequest, "technicianId=" + technicianId);
        return technicianService.getTechnician(technicianId);
    }

    /** Logs an endpoint's name, URI path, and safe parameter summary without personal data. */
    private void logRequest(String methodName, HttpServletRequest servletRequest, String parameters) {
        LOGGER.info("method={}, uri={}, parameters={}", methodName, servletRequest.getRequestURI(), parameters);
    }
}
