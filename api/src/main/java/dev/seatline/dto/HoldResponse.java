package dev.seatline.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Schema(description = "A seat hold with its database expiry and confirmation state.")
public record HoldResponse(UUID id, long showId, List<String> seats, Instant expiresAt, boolean confirmed) {}
