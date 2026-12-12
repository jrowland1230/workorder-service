package com.qts.orders.service;

import com.qts.orders.dto.CreateTechnicianRequest;
import com.qts.orders.dto.TechnicianResponse;
import com.qts.orders.entity.Technician;
import com.qts.orders.exception.BusinessConflictException;
import com.qts.orders.exception.ResourceNotFoundException;
import com.qts.orders.mapper.WorkOrderMapper;
import com.qts.orders.repository.TechnicianRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests for technician profile creation and lookup. */
@ExtendWith(MockitoExtension.class)
class TechnicianServiceImplTest {
    @Mock private TechnicianRepository technicianRepository;
    @Mock private WorkOrderMapper workOrderMapper;
    @InjectMocks private TechnicianServiceImpl technicianService;

    /** Creates a technician and maps the saved entity to its response DTO. */
    @Test
    void createsTechnicianWhenEmailIsAvailable() {
        CreateTechnicianRequest request = new CreateTechnicianRequest("Alex Tech", "alex@example.test");
        Technician technician = new Technician(request.name(), request.email());
        TechnicianResponse expected = response(technician);
        when(technicianRepository.existsByEmailIgnoreCase(request.email())).thenReturn(false);
        when(workOrderMapper.toTechnician(request)).thenReturn(technician);
        when(technicianRepository.saveAndFlush(technician)).thenReturn(technician);
        when(workOrderMapper.toTechnicianResponse(technician)).thenReturn(expected);

        assertThat(technicianService.createTechnician(request)).isEqualTo(expected);
        verify(technicianRepository).saveAndFlush(technician);
    }

    /** Rejects duplicate email addresses without attempting persistence. */
    @Test
    void rejectsDuplicateTechnicianEmail() {
        CreateTechnicianRequest request = new CreateTechnicianRequest("Alex Tech", "alex@example.test");
        when(technicianRepository.existsByEmailIgnoreCase(request.email())).thenReturn(true);

        assertThatThrownBy(() -> technicianService.createTechnician(request))
                .isInstanceOf(BusinessConflictException.class)
                .hasMessageContaining("email already exists");
    }

    /** Lists active technicians and maps each entity to its response DTO. */
    @Test
    void listsActiveTechnicians() {
        Technician first = new Technician("Alex", "alex-list@example.test");
        Technician second = new Technician("Blair", "blair-list@example.test");
        when(technicianRepository.findAllByActiveTrueOrderByNameAsc()).thenReturn(List.of(first, second));
        when(workOrderMapper.toTechnicianResponse(first)).thenReturn(response(first));
        when(workOrderMapper.toTechnicianResponse(second)).thenReturn(response(second));

        assertThat(technicianService.findActiveTechnicians())
                .extracting(TechnicianResponse::id).containsExactly(first.getId(), second.getId());
    }

    /** Gets an existing technician and maps it to its API representation. */
    @Test
    void getsTechnicianById() {
        Technician technician = new Technician("Alex", "alex-get@example.test");
        TechnicianResponse expected = response(technician);
        when(technicianRepository.findById(technician.getId())).thenReturn(Optional.of(technician));
        when(workOrderMapper.toTechnicianResponse(technician)).thenReturn(expected);

        assertThat(technicianService.getTechnician(technician.getId())).isEqualTo(expected);
    }

    /** Reports a not-found error when the technician UUID is unknown. */
    @Test
    void rejectsUnknownTechnicianId() {
        var technicianId = java.util.UUID.randomUUID();
        when(technicianRepository.findById(technicianId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> technicianService.getTechnician(technicianId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(technicianId.toString());
    }

    /** Builds the expected public representation for a technician entity. */
    private TechnicianResponse response(Technician technician) {
        return new TechnicianResponse(technician.getId(), technician.getName(), technician.getEmail(),
                technician.isActive(), technician.getCreatedAt());
    }
}
