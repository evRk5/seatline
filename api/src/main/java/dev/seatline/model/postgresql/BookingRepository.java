package dev.seatline.model.postgresql;

import lombok.RequiredArgsConstructor;

import dev.seatline.model.Hold;

import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
@RequiredArgsConstructor
public class BookingRepository {
    private final JdbcTemplate db;

    public void lockRequest(String owner, UUID key) {
        db.queryForList("SELECT pg_advisory_xact_lock(hashtextextended(?,0))", owner+"/"+key);
    }

    public Optional<UUID> priorRequest(String owner, UUID key) {
        return db.queryForList("SELECT id FROM holds WHERE owner_id=? AND request_key=?",UUID.class,owner,key).stream().findFirst();
    }

    public int lockSeats(long show,List<String> seats) {
        var rows = db.queryForList("""
            SELECT seat FROM inventory WHERE show_id=? AND seat=ANY(string_to_array(?,','))
            ORDER BY seat FOR UPDATE
            """,String.class,show,String.join(",",seats));
        return rows.size();
    }

    public boolean unavailable(long show, String labels) {
        return Boolean.TRUE.equals(db.queryForObject("""
            SELECT EXISTS(SELECT FROM inventory i JOIN holds h ON h.id=i.hold_id
            WHERE i.show_id=? AND i.seat=ANY(string_to_array(?,',')) AND
            (h.confirmed OR h.expires_at>clock_timestamp()))
            """,Boolean.class,show,labels));
    }

    public void insertHold(UUID id, String owner, UUID key, long show, String labels) {
        db.update("""
            INSERT INTO holds(id,owner_id,request_key,show_id,seats,expires_at)
            VALUES(?,?,?,?,string_to_array(?,','),clock_timestamp()+interval '5 minutes')
            """,id,owner,key,show,labels);
        db.update("UPDATE inventory SET hold_id=? WHERE show_id=? AND seat=ANY(string_to_array(?,','))",
            id,show,labels);
    }

    public boolean confirmIfActive(UUID id) {
        return db.update("""
            UPDATE holds SET confirmed=true WHERE id=? AND expires_at>clock_timestamp()
            AND cardinality(seats)=(SELECT count(*) FROM inventory WHERE hold_id=?)
            """,id,id) == 1;
    }
}
