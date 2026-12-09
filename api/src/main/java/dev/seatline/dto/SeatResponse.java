package dev.seatline.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Availability estimate for one seat. The hold operation checks live inventory.")
public record SeatResponse(String seat, boolean available) {}
