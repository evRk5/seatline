package dev.seatline.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.seatline.model.SeatAvailability;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.boot.autoconfigure.cache.CacheProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.annotation.CachingConfigurer;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.interceptor.CacheErrorHandler;
import org.springframework.cache.interceptor.LoggingCacheErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.RedisSerializer;

@Configuration(proxyBeanMethods = false)
@EnableCaching
@EnableConfigurationProperties(CacheProperties.class)
public class RedisConfig implements CachingConfigurer {
    public static final String SEAT_MAPS = "seatMaps";

    @Bean
    RedisCacheManager redisCacheManager(RedisConnectionFactory connection, ObjectMapper applicationJson,
                                        CacheProperties cacheProperties, RedisSettings settings) {
        CacheProperties.Redis redis = cacheProperties.getRedis();
        String prefix = redis.getKeyPrefix();
        if (!redis.isUseKeyPrefix() || prefix == null || prefix.isBlank()) {
            throw new IllegalArgumentException("Seat maps require a nonempty Redis cache key prefix");
        }

        Duration ttl = redis.getTimeToLive();
        long baseMillis = ttl == null ? 0 : ttl.toMillis();
        if (baseMillis < 1 || baseMillis > Long.MAX_VALUE / 100) {
            throw new IllegalArgumentException("Invalid spring.cache.redis.time-to-live. Seat maps need a TTL of at least 1 ms.");
        }
        long jitterMillis = baseMillis * settings.seatMapJitterPercent() / 100;

        var cacheJson = applicationJson.copy()
            .deactivateDefaultTyping()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        var valueType = cacheJson.getTypeFactory().constructCollectionType(List.class, SeatAvailability.class);
        var serializer = new Jackson2JsonRedisSerializer<List<SeatAvailability>>(cacheJson, valueType);
        // Preserve the seatmap:<showId> key format across upgrades.
        var seatMaps = RedisCacheConfiguration.defaultCacheConfig()
            .computePrefixWith(name -> prefix)
            .serializeKeysWith(SerializationPair.fromSerializer(RedisSerializer.string()))
            .serializeValuesWith(SerializationPair.fromSerializer(serializer))
            .entryTtl((key, value) -> Duration.ofMillis(
                baseMillis + ThreadLocalRandom.current().nextLong(-jitterMillis, jitterMillis + 1)));
        if (!redis.isCacheNullValues()) {
            seatMaps = seatMaps.disableCachingNullValues();
        }

        var builder = RedisCacheManager.builder(connection)
            .withInitialCacheConfigurations(Map.of(SEAT_MAPS, seatMaps))
            .disableCreateOnMissingCache()
            .transactionAware();
        if (redis.isEnableStatistics()) {
            builder.enableStatistics();
        }
        return builder.build();
    }

    @Override
    public CacheErrorHandler errorHandler() {
        return new LoggingCacheErrorHandler();
    }
}
