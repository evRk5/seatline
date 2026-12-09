package dev.seatline.model.postgresql;

import lombok.RequiredArgsConstructor;

import dev.seatline.model.SeatAvailability;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class CatalogRepository {
    private final JdbcTemplate db;

    public List<SeatAvailability> seats(long id) {
        return db.query("""
            SELECT i.seat,(h.id IS NULL OR (NOT h.confirmed AND h.expires_at<=clock_timestamp())) AS available
            FROM inventory i LEFT JOIN holds h ON h.id=i.hold_id WHERE i.show_id=? ORDER BY i.seat
            """,(rs,n) -> new SeatAvailability(rs.getString("seat"),rs.getBoolean("available")),id);
    }
}
