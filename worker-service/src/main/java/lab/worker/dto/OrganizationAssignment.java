package lab.worker.dto;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;

public record OrganizationAssignment(
    @Positive(message = "must be greater than 0") Long expectedOrganizationId,
    @NotNull(message = "is required") @Positive(message = "must be greater than 0")
        Long organizationId) {}
