package dev.seatline.service;

import dev.seatline.config.RedisConfig;
import dev.seatline.model.SeatAvailability;
import dev.seatline.model.Show;
import dev.seatline.model.postgresql.CatalogRepository;
import dev.seatline.model.postgresql.ShowStore;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CatalogQueries {
    private final ShowStore shows;
    private final CatalogRepository repository;

    public List<Show> shows() {
        return shows.findAllByOrderByIdAsc();
    }

    @Cacheable(cacheNames = RedisConfig.SEAT_MAPS, key = "#p0", unless = "#result == null || #result.isEmpty()")
    public List<SeatAvailability> seats(long id) {
        return repository.seats(id);
    }
}
