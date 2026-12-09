package dev.seatline.model.postgresql;

import lombok.RequiredArgsConstructor;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class TicketRepository {
    private final JdbcTemplate db;

    public int issue(UUID booking) {
        return db.update("""
            INSERT INTO tickets(booking,seat)
            SELECT id,unnest(seats) FROM holds WHERE id=? AND confirmed
            ON CONFLICT(booking,seat) DO NOTHING
            """, booking);
    }

    public boolean exists(UUID booking) {
        return Boolean.TRUE.equals(db.queryForObject(
            "SELECT EXISTS(SELECT FROM tickets WHERE booking=?)", Boolean.class, booking));
    }
}
