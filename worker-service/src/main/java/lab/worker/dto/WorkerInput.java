package lab.worker.dto;

import javax.validation.Valid;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Positive;
import javax.validation.constraints.Size;
import java.time.OffsetDateTime;
import lab.worker.model.Position;
import lab.worker.model.Status;

public record WorkerInput(
    @NotNull(message = "is required") @Size(min = 1, message = "must not be empty") String name,
    @NotNull(message = "is required") @Valid CoordinatesInput coordinates,
    @NotNull(message = "is required") @Positive(message = "must be greater than 0") Double salary,
    OffsetDateTime endDate,
    @NotNull(message = "is required") Position position,
    @NotNull(message = "is required") Status status,
    @NotNull(message = "is required") @Valid PersonInput person) {}
