package dev.seatline.api;

import lombok.RequiredArgsConstructor;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.ProblemDetail;

import dev.seatline.common.endpoints.Endpoints;

import dev.seatline.dto.CreateHoldRequest;
import dev.seatline.dto.HoldResponse;
import dev.seatline.dto.ShowResponse;
import dev.seatline.dto.SeatResponse;
import dev.seatline.dto.TicketResponse;
import dev.seatline.common.mapper.BookingMapper;

import dev.seatline.service.HoldLimit;
import dev.seatline.service.CatalogQueries;
import dev.seatline.service.Bookings;
import java.util.List;
import java.util.UUID;
import jakarta.validation.Valid;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import static org.springframework.http.HttpStatus.CREATED;

@RestController
@RequiredArgsConstructor
class BookingController {
    private final BookingMapper mapper;
    private final Bookings bookings;
    private final HoldLimit limit;
    private final CatalogQueries catalog;

    @Operation(summary = "List shows", responses = {
        @ApiResponse(responseCode = "200", description = "Success", useReturnTypeSchema = true)
    })
    @GetMapping(Endpoints.SHOWS)
    List<ShowResponse> shows() { return mapper.shows(catalog.shows()); }

    @Operation(summary = "Read the seat map", responses = {
        @ApiResponse(responseCode = "200", description = "Success", useReturnTypeSchema = true)
    })
    @GetMapping(Endpoints.SEATS)
    List<SeatResponse> seats(@PathVariable long id) {
        return mapper.seats(catalog.seats(id));
    }

    @Operation(summary = "Reserve seats for five minutes", responses = {
        @ApiResponse(responseCode = "201", description = "Success", useReturnTypeSchema = true),
        @ApiResponse(responseCode = "400", description = "Invalid request", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
        @ApiResponse(responseCode = "404", description = "Unknown seat", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "409", description = "Seat unavailable or idempotency key reused", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "429", description = "Hold attempt limit reached", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class))),
        @ApiResponse(responseCode = "503", description = "Hold admission unavailable", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @PostMapping(Endpoints.HOLDS) @ResponseStatus(CREATED) @SecurityRequirement(name="customer")
    HoldResponse reserve(@AuthenticationPrincipal Jwt user,@Parameter(description = "Reuse this UUID when retrying the same seat selection.") @RequestHeader("Idempotency-Key") UUID key,
                             @Valid @RequestBody CreateHoldRequest body) {
        limit.check(user.getSubject());
        return mapper.toResponse(bookings.reserve(user.getSubject(),key,body));
    }

    @SecurityRequirement(name="customer")
    @Operation(summary = "Read your hold", responses = {
        @ApiResponse(responseCode = "200", description = "Success", useReturnTypeSchema = true),
        @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
        @ApiResponse(responseCode = "404", description = "Hold unavailable to this customer", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(Endpoints.HOLD)
    HoldResponse get(@AuthenticationPrincipal Jwt user,@PathVariable UUID id) {
        return mapper.toResponse(bookings.receipt(user.getSubject(),id));
    }

    @SecurityRequirement(name="customer")
    @Operation(summary = "List issued tickets for your hold", responses = {
        @ApiResponse(responseCode = "200", description = "Success", useReturnTypeSchema = true),
        @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content),
        @ApiResponse(responseCode = "404", description = "Hold unavailable to this customer", content = @Content(mediaType = "application/problem+json", schema = @Schema(implementation = ProblemDetail.class)))
    })
    @GetMapping(Endpoints.TICKETS)
    List<TicketResponse> tickets(@AuthenticationPrincipal Jwt user,@PathVariable UUID id) {
        return mapper.tickets(bookings.tickets(user.getSubject(), id));
    }
}
