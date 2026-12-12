package com.qts.orders.service;

import com.qts.orders.dto.CreateTechnicianRequest;
import com.qts.orders.dto.TechnicianResponse;

import java.util.List;
import java.util.UUID;

/** Application operations for technician management. */
public interface TechnicianService {
    /** Creates a technician from validated profile data. */
    TechnicianResponse createTechnician(CreateTechnicianRequest request);
    /** Lists currently active technicians. */
    List<TechnicianResponse> findActiveTechnicians();
    /** Finds a technician by UUID or reports 404. */
    TechnicianResponse getTechnician(UUID technicianId);
}
