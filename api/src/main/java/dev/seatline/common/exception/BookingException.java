package dev.seatline.common.exception;

import dev.seatline.common.enums.BookingError;
import org.springframework.web.server.ResponseStatusException;

public final class BookingException extends ResponseStatusException {
    public BookingException(BookingError error) {
        super(error.status(), error.name());
    }
}
