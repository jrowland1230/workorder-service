package com.qts.orders.controller;

import com.qts.orders.dto.AssignTechnicianRequest;
import com.qts.orders.dto.CreateWorkOrderRequest;
import com.qts.orders.dto.UnassignTechnicianRequest;
import com.qts.orders.dto.UpdateWorkOrderStatusRequest;
import com.qts.orders.dto.WorkOrderChangeResponse;
import com.qts.orders.dto.WorkOrderResponse;
import com.qts.orders.enums.WorkOrderStatus;
import com.qts.orders.service.WorkOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.security.Principal;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** REST endpoints for work-order creation, assignment, progress, search and audit. */
@RestController
@RequestMapping("/api/v1/work-orders")
@Tag(name = "Work orders", description = "Maintenance and repair work order operations")
public class WorkOrderController {
    private static final Logger LOGGER = LoggerFactory.getLogger(WorkOrderController.class);
    private final WorkOrderService workOrderService;

    /** Injects the work-order application service. */
    public WorkOrderController(WorkOrderService workOrderService) {
        this.workOrderService = workOrderService;
    }

    /** Creates a work order and returns its generated UUID and initial OPEN stage. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a work order")
    @ApiResponses({@ApiResponse(responseCode = "201", description = "Work order created"),
        @ApiResponse(responseCode = "400", description = "Invalid request")})
    public WorkOrderResponse createWorkOrder(@Valid @RequestBody CreateWorkOrderRequest request,
                                             @Parameter(hidden = true) Principal principal,
                                             @Parameter(hidden = true) HttpServletRequest servletRequest) {
        logRequest("createWorkOrder", servletRequest, "titleLength=" + request.title().length()
                + ", descriptionLength=" + request.description().length());
        return workOrderService.createWorkOrder(request, actorName(principal));
    }

    /** Retrieves one work order, including assigned technicians. */
    @GetMapping("/{workOrderId}")
    @Operation(summary = "Get a work order")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Work order found"),
        @ApiResponse(responseCode = "404", description = "Work order not found")})
    public WorkOrderResponse getWorkOrder(@Parameter(description = "Work-order UUID") @PathVariable UUID workOrderId,
                                          @Parameter(hidden = true) HttpServletRequest servletRequest) {
        logRequest("getWorkOrder", servletRequest, "workOrderId=" + workOrderId);
        return workOrderService.getWorkOrder(workOrderId);
    }

    /** Searches using optional status, technician UUID and title/description text. */
    @GetMapping
    @Operation(summary = "Search work orders")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Matching work orders")})
    public List<WorkOrderResponse> searchWorkOrders(@Parameter(description = "Filter by lifecycle stage",
                                                            schema = @Schema(implementation = WorkOrderStatus.class))
                                                    @RequestParam(required = false) String status,
                                                    @Parameter(description = "Filter by assigned technician UUID") @RequestParam(required = false) UUID technicianId,
                                                    @Parameter(description = "Substring searched in title and description") @RequestParam(required = false) String query,
                                                    @Parameter(hidden = true) HttpServletRequest servletRequest) {
        WorkOrderStatus normalizedStatus = parseStatus(status);
        logRequest("searchWorkOrders", servletRequest, "status=" + normalizedStatus + ", technicianId=" + technicianId
                + ", queryProvided=" + (query != null && !query.isBlank()));
        return workOrderService.searchWorkOrders(normalizedStatus, technicianId, query);
    }

    /** Adds a technician to the work order using its expected version. */
    @PostMapping("/{workOrderId}/technicians")
    @Operation(summary = "Assign a technician")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Technician assigned"),
        @ApiResponse(responseCode = "404", description = "Work order or technician not found"), @ApiResponse(responseCode = "409", description = "Stale version or invalid assignment")})
    public WorkOrderResponse assignTechnician(@PathVariable UUID workOrderId, @Valid @RequestBody AssignTechnicianRequest request,
                                               @Parameter(hidden = true) Principal principal,
                                               @Parameter(hidden = true) HttpServletRequest servletRequest) {
        logRequest("assignTechnician", servletRequest, "workOrderId=" + workOrderId + ", technicianId=" + request.technicianId()
                + ", version=" + request.version());
        return workOrderService.assignTechnician(workOrderId, request, actorName(principal));
    }

    /** Removes an assignment while work is OPEN or ASSIGNED. */
    @DeleteMapping("/{workOrderId}/technicians")
    @Operation(summary = "Remove a technician assignment")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Technician removed"),
        @ApiResponse(responseCode = "409", description = "Work has started or version is stale")})
    public WorkOrderResponse unassignTechnician(@PathVariable UUID workOrderId, @Valid @RequestBody UnassignTechnicianRequest request,
                                                @Parameter(hidden = true) Principal principal,
                                                @Parameter(hidden = true) HttpServletRequest servletRequest) {
        logRequest("unassignTechnician", servletRequest, "workOrderId=" + workOrderId + ", technicianId=" + request.technicianId()
                + ", version=" + request.version());
        return workOrderService.unassignTechnician(workOrderId, request, actorName(principal));
    }

    /** Changes the lifecycle stage when the actor technician is assigned and the transition is allowed. */
    @PatchMapping("/{workOrderId}/status")
    @Operation(summary = "Update work-order status")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Status updated"),
        @ApiResponse(responseCode = "409", description = "Transition is invalid or version is stale")})
    public WorkOrderResponse updateStatus(@PathVariable UUID workOrderId, @Valid @RequestBody UpdateWorkOrderStatusRequest request,
                                          @Parameter(hidden = true) Principal principal,
                                          @Parameter(hidden = true) HttpServletRequest servletRequest) {
        logRequest("updateStatus", servletRequest, "workOrderId=" + workOrderId + ", status=" + request.status()
                + ", technicianId=" + request.technicianId() + ", version=" + request.version());
        return workOrderService.updateStatus(workOrderId, request, actorName(principal));
    }

    /** Returns audit events in chronological order. */
    @GetMapping("/{workOrderId}/history")
    @Operation(summary = "Review work-order changes")
    @ApiResponses({@ApiResponse(responseCode = "200", description = "Chronological audit history"),
        @ApiResponse(responseCode = "404", description = "Work order not found")})
    public List<WorkOrderChangeResponse> getHistory(@PathVariable UUID workOrderId,
                                                    @Parameter(hidden = true) HttpServletRequest servletRequest) {
        logRequest("getHistory", servletRequest, "workOrderId=" + workOrderId);
        return workOrderService.getHistory(workOrderId);
    }

    /** Logs an endpoint's name, URI path, and safe parameter summary without request contents. */
    private void logRequest(String methodName, HttpServletRequest servletRequest, String parameters) {
        LOGGER.info("method={}, uri={}, parameters={}", methodName, servletRequest.getRequestURI(), parameters);
    }

    /** Returns the authenticated principal name, or an explicit placeholder until JWT auth is enabled. */
    private String actorName(Principal principal) {
        return principal == null ? "anonymous" : principal.getName();
    }

    /** Parses a case-insensitive lifecycle query value and returns HTTP 400 for unsupported stages. */
    private WorkOrderStatus parseStatus(String status) {
        if (status == null || status.isBlank()) return null;
        try {
            return WorkOrderStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid work-order status: " + status, exception);
        }
    }
}
