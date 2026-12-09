package dev.seatline.model.postgresql;

import dev.seatline.model.Hold;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HoldStore extends JpaRepository<Hold, UUID> {
    Optional<Hold> findByOwnerIdAndId(String owner, UUID id);
}
