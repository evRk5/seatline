package dev.seatline.service;

import dev.seatline.config.RedisConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class SeatMapInvalidation {
    public record InventoryChanged(long showId) {}

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @CacheEvict(cacheNames = RedisConfig.SEAT_MAPS, key = "#p0.showId()")
    public void invalidate(InventoryChanged event) {
        // Evict after commit so the actual Redis call runs through the cache error handler.
    }
}
