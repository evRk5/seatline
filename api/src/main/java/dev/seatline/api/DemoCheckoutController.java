package dev.seatline.api;

import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.ProblemDetail;

import dev.seatline.common.endpoints.Endpoints;

import dev.seatline.dto.HoldResponse;
import dev.seatline.common.mapper.BookingMapper;

import dev.seatline.service.Bookings;
import java.util.UUID;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.context.annotation.Profile;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("demo")
@RequiredArgsConstructor
class DemoCheckoutController {
    private final BookingMapper mapper;
    private final Bookings bookings;

    @Operation(summary = "Confirm a hold using simulated checkout", responses = {
        @ApiResponse(responseCode = "200", description = "Success", useReturnTypeSchema = true),
        @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
        @ApiResponse(responseCode = "404", description = "Hold unavailable to this customer", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "409", description = "Hold expired", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping(Endpoints.DEMO_CHECKOUT) @SecurityRequirement(name="customer")
    HoldResponse checkout(@AuthenticationPrincipal Jwt user,@PathVariable UUID id) {
        return mapper.toResponse(bookings.confirm(user.getSubject(),id));
    }
}
