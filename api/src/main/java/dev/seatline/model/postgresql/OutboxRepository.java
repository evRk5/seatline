package dev.seatline.model.postgresql;

import lombok.RequiredArgsConstructor;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class OutboxRepository {
    private final JdbcTemplate db;

    public void enqueue(UUID id) {
        db.update("INSERT INTO outbox(booking) VALUES(?)", id);
    }

    public Optional<UUID> lockNextUnpublished() {
        return db.queryForList("""
            SELECT booking FROM outbox WHERE NOT published ORDER BY created_at
            LIMIT 1 FOR UPDATE SKIP LOCKED
            """,UUID.class).stream().findFirst();
    }

    public void markPublished(UUID id) {
        db.update("UPDATE outbox SET published=true WHERE booking=?", id);
    }
}
