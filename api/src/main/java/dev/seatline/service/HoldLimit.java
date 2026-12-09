package dev.seatline.service;

import dev.seatline.config.RedisSettings;
import lombok.RequiredArgsConstructor;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import dev.seatline.common.exception.BookingException;
import dev.seatline.common.enums.BookingError;

@Component
@RequiredArgsConstructor
public class HoldLimit {
    private static final Logger log = LoggerFactory.getLogger(HoldLimit.class);
    private static final DefaultRedisScript<Long> WINDOW=new DefaultRedisScript<>("""
        local count=redis.call('INCR',KEYS[1])
        if count==1 then redis.call('EXPIRE',KEYS[1],60) end
        return count
        """,Long.class);
    private final StringRedisTemplate redis;
    private final RedisSettings settings;

    public void check(String owner) {
        Long count;
        try {
            count=redis.execute(WINDOW,List.of(settings.holdAttemptPrefix()+owner));
        } catch (DataAccessException unavailable) {
            log.warn("Redis hold admission failed ({})", unavailable.getClass().getSimpleName());
            throw new BookingException(BookingError.ADMISSION_UNAVAILABLE);
        }
        if (count == null) throw new BookingException(BookingError.ADMISSION_UNAVAILABLE);
        if (count > 30)
            throw new BookingException(BookingError.RATE_LIMITED);
    }
}
