package lab.hr.dto;

import lab.hr.api.model.WorkerDto;

public record WorkerOrganizationDto(WorkerDto worker, Long organizationId) {}
