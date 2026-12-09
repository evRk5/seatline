package dev.seatline.service;

import jakarta.persistence.EntityManager;
import org.springframework.context.ApplicationEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;

import dev.seatline.model.postgresql.TicketStore;

import dev.seatline.model.postgresql.HoldStore;

import dev.seatline.dto.CreateHoldRequest;
import dev.seatline.model.Hold;
import dev.seatline.model.Ticket;

import java.util.*;
import dev.seatline.model.postgresql.BookingRepository;
import dev.seatline.model.postgresql.OutboxRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import dev.seatline.common.exception.BookingException;
import dev.seatline.common.enums.BookingError;

@PreAuthorize("isAuthenticated() and #p0 == authentication.name")
@Service
@org.springframework.validation.annotation.Validated
@RequiredArgsConstructor
public class Bookings {
    private final EntityManager entities;
    private final ApplicationEventPublisher events;
    private final HoldStore holds;
    private final TicketStore tickets;
    private final BookingRepository repository;
    private final OutboxRepository outbox;

    public Hold receipt(String owner, UUID id) {
        return holds.findByOwnerIdAndId(owner, id)
            .orElseThrow(() -> new BookingException(BookingError.HOLD_NOT_FOUND));
    }

    public List<Ticket> tickets(String owner, UUID id) {
        receipt(owner,id);
        return tickets.findByBookingIdOrderBySeat(id);
    }

    @Transactional
    public Hold reserve(String owner, UUID key, @jakarta.validation.Valid CreateHoldRequest request) {
        var seats = request.seats().stream().sorted().distinct().toList();
        if (seats.size()!=request.seats().size()) throw new BookingException(BookingError.DUPLICATE_SEAT);
        // Serialize concurrent retries before checking or creating their shared record.
        repository.lockRequest(owner, key);
        var previous = repository.priorRequest(owner, key);
        if (previous.isPresent()) {
            var existing = receipt(owner,previous.get());
            if (existing.getShowId()!=request.showId() || !Arrays.asList(existing.getSeats()).equals(seats))
                throw new BookingException(BookingError.IDEMPOTENCY_KEY_REUSED);
            return existing;
        }
        lockSeats(request.showId(),seats);
        String labels = String.join(",",seats);
        if (repository.unavailable(request.showId(), labels)) throw new BookingException(BookingError.SEAT_UNAVAILABLE);
        UUID id = UUID.randomUUID();
        repository.insertHold(id, owner, key, request.showId(), labels);
        events.publishEvent(new SeatMapInvalidation.InventoryChanged(request.showId()));
        return receipt(owner,id);
    }

    private void lockSeats(long show,List<String> seats) {
        if (repository.lockSeats(show,seats)!=seats.size()) throw new BookingException(BookingError.SEAT_NOT_FOUND);
    }

    @Transactional
    public Hold confirm(String owner, UUID id) {
        var hold = receipt(owner,id);
        lockSeats(hold.getShowId(),Arrays.asList(hold.getSeats()));
        // The lock may have waited for another checkout. Refresh the managed row after acquiring it.
        entities.refresh(hold);
        if (hold.isConfirmed()) return hold;
        if (!repository.confirmIfActive(id)) throw new BookingException(BookingError.HOLD_EXPIRED);
        outbox.enqueue(id);
        events.publishEvent(new SeatMapInvalidation.InventoryChanged(hold.getShowId()));
        entities.refresh(hold);
        return hold;
    }
}
