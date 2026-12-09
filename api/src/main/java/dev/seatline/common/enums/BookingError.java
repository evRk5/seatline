package dev.seatline.common.enums;

import org.springframework.http.HttpStatus;

public enum BookingError {
    ADMISSION_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE),
    DUPLICATE_SEAT(HttpStatus.BAD_REQUEST),
    HOLD_EXPIRED(HttpStatus.CONFLICT),
    HOLD_NOT_FOUND(HttpStatus.NOT_FOUND),
    IDEMPOTENCY_KEY_REUSED(HttpStatus.CONFLICT),
    RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS),
    SEAT_NOT_FOUND(HttpStatus.NOT_FOUND),
    SEAT_UNAVAILABLE(HttpStatus.CONFLICT);

    private final HttpStatus status;

    BookingError(HttpStatus status) { this.status = status; }
    public HttpStatus status() { return status; }
}
