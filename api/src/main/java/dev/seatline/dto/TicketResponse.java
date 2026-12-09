package dev.seatline.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.UUID;

@Schema(description = "One issued ticket for a confirmed seat.")
public record TicketResponse(UUID id, String seat) {}
