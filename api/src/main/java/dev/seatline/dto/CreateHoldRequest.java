package dev.seatline.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.*;
import java.util.List;

@Schema(description = "One to eight distinct seats for the same show. All seats are reserved together.")
public record CreateHoldRequest(@Schema(example = "1") @Positive long showId, 
        @Schema(example = "[\"A1\",\"A2\"]") @NotNull @Size(min=1, max=8) List<@NotNull @Pattern(regexp="[A-Z][0-9]{1,3}") String> seats) {}
