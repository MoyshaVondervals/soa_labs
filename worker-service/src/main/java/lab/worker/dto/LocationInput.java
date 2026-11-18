package lab.worker.dto;

import javax.validation.constraints.NotNull;

public record LocationInput(
    @NotNull(message = "is required") Float x,
    @NotNull(message = "is required") Double y,
    @NotNull(message = "is required") Integer z,
    String name) {}
