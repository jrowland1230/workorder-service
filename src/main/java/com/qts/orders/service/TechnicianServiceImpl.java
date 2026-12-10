package com.qts.orders.service;

import com.qts.orders.dto.CreateTechnicianRequest;
import com.qts.orders.dto.TechnicianResponse;
import com.qts.orders.exception.BusinessConflictException;
import com.qts.orders.exception.ResourceNotFoundException;
import com.qts.orders.mapper.WorkOrderMapper;
import com.qts.orders.repository.TechnicianRepository;
import io.micrometer.observation.annotation.Observed;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Transactional technician application service. */
@Service
public class TechnicianServiceImpl implements TechnicianService {
    private final TechnicianRepository technicianRepository;
    private final WorkOrderMapper workOrderMapper;

    /** Injects persistence and mapping collaborators. */
    public TechnicianServiceImpl(TechnicianRepository technicianRepository,
                                 WorkOrderMapper workOrderMapper) {
        this.technicianRepository = technicianRepository;
        this.workOrderMapper = workOrderMapper;
    }

    /** Creates a technician, rejecting duplicate email addresses. */
    @Override @Observed(name = "technician.service.create", contextualName = "technicianCreate")
    @Transactional
    public TechnicianResponse createTechnician(CreateTechnicianRequest request) {
        if (technicianRepository.existsByEmailIgnoreCase(request.email())) throw new BusinessConflictException("A technician with that email already exists");
        return workOrderMapper.toTechnicianResponse(technicianRepository.saveAndFlush(workOrderMapper.toTechnician(request)));
    }

    /** Returns active technicians in name order. */
    @Override @Observed(name = "technician.service.list", contextualName = "technicianList")
    @Transactional(readOnly = true)
    public List<TechnicianResponse> findActiveTechnicians() {
        return technicianRepository.findAllByActiveTrueOrderByNameAsc().stream().map(workOrderMapper::toTechnicianResponse).toList();
    }

    /** Loads a technician or raises a safe not-found error. */
    @Override @Observed(name = "technician.service.get", contextualName = "technicianGet")
    @Transactional(readOnly = true)
    public TechnicianResponse getTechnician(UUID technicianId) {
        return technicianRepository.findById(technicianId).map(workOrderMapper::toTechnicianResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Technician not found: " + technicianId));
    }
}
