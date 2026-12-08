package com.qts.orders.controller;

import com.qts.orders.dto.CreateTechnicianRequest;
import com.qts.orders.dto.TechnicianResponse;
import com.qts.orders.service.TechnicianService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** REST endpoints for technician records. */
@RestController
@RequestMapping("/api/v1/technicians")
@Tag(name = "Technicians", description = "Technician directory operations")
public class TechnicianController {
    private final TechnicianService technicianService;

    /** Injects the technician application service. */
    public TechnicianController(TechnicianService technicianService) { this.technicianService = technicianService; }

    /** Creates a technician profile. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a technician")
    @ApiResponses({@ApiResponse(responseCode = "201", description = "Technician created"), @ApiResponse(responseCode = "400", description = "Invalid request"), @ApiResponse(responseCode = "409", description = "Email already exists")})
    public TechnicianResponse createTechnician(@Valid @RequestBody CreateTechnicianRequest request) {
        return technicianService.createTechnician(request);
    }

    /** Lists active technicians. */
    @GetMapping
    @Operation(summary = "List active technicians")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Active technicians")})
    public List<TechnicianResponse> findActiveTechnicians() { return technicianService.findActiveTechnicians(); }

    /** Gets a technician by UUID. */
    @GetMapping("/{technicianId}")
    @Operation(summary = "Get a technician")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Technician found"), @ApiResponse(responseCode = "404", description = "Technician not found")})
    public TechnicianResponse getTechnician(@Parameter(description = "Technician UUID") @PathVariable UUID technicianId) {
        return technicianService.getTechnician(technicianId);
    }
}
