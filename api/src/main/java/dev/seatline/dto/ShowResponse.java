package dev.seatline.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "A show in the public catalog.")
public record ShowResponse(long id, String title) {}
