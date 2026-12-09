package dev.seatline.model.postgresql;

import dev.seatline.model.Show;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShowStore extends JpaRepository<Show, Long> {
    List<Show> findAllByOrderByIdAsc();
}
