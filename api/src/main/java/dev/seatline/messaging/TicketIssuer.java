package dev.seatline.messaging;

import lombok.RequiredArgsConstructor;

import java.util.UUID;
import org.springframework.context.annotation.Profile;
import dev.seatline.model.postgresql.TicketRepository;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("worker")
@RequiredArgsConstructor
class TicketIssuer {
    private final TicketRepository tickets;

    @KafkaListener(topics="${seatline.kafka.confirmed-topic}", groupId="${seatline.kafka.ticket-group}")
    @Transactional
    public void issue(String value) {
        if (value == null) throw new IllegalArgumentException("Missing booking ID");
        UUID booking = UUID.fromString(value);
        if (!booking.toString().equalsIgnoreCase(value)) throw new IllegalArgumentException("Invalid booking ID");
        int inserted = tickets.issue(booking);
        if (inserted == 0 && !tickets.exists(booking)) {
            throw new IllegalStateException("No confirmed booking for event " + booking);
        }
    }
}
