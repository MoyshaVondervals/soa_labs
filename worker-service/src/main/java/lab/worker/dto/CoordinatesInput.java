package lab.worker.dto;

import javax.validation.constraints.Max;
import javax.validation.constraints.NotNull;

public record CoordinatesInput(
    @NotNull(message = "is required") Long x,
    @NotNull(message = "is required") @Max(value = 714, message = "must be less than or equal to 714")
        Long y) {}
