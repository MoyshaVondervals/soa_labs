package lab.worker.dto;

import javax.validation.Valid;
import javax.validation.constraints.NotNull;
import lab.worker.model.Country;
import lab.worker.model.EyeColor;
import lab.worker.model.HairColor;

public record PersonInput(
    String passportID,
    @NotNull(message = "is required") EyeColor eyeColor,
    @NotNull(message = "is required") HairColor hairColor,
    Country nationality,
    @Valid LocationInput location) {}
