package dev.seatline.model.postgresql;

import dev.seatline.model.Ticket;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TicketStore extends JpaRepository<Ticket, UUID> {
    List<Ticket> findByBookingIdOrderBySeat(UUID bookingId);
}
