package dev.seatline.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.seatline.model.SeatAvailability;
import dev.seatline.service.SeatMapInvalidation;
import dev.seatline.service.SeatMapInvalidation.InventoryChanged;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RedisConfigTest {
    private final RedisConnectionFactory redis = mock(RedisConnectionFactory.class);
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withUserConfiguration(RedisConfig.class, SeatMapInvalidation.class, TestConfiguration.class)
        .withBean(RedisConnectionFactory.class, () -> redis)
        .withBean(ObjectMapper.class, ObjectMapper::new)
        .withPropertyValues(
            "spring.cache.redis.time-to-live=2s",
            "spring.cache.redis.key-prefix=seatmap:",
            "spring.cache.redis.cache-null-values=false",
            "seatline.redis.seat-map-jitter-percent=15",
            "seatline.redis.hold-attempt-prefix=hold-attempts:"
        );

    @Test
    void configuresOneTypedCacheWithBoundedExpiry() {
        contextRunner.run(context -> {
            var manager = context.getBean(RedisCacheManager.class);
            assertThat(manager.getCacheNames()).containsExactly(RedisConfig.SEAT_MAPS);
            assertThat(manager.getCache("unknown")).isNull();
            var cache = manager.getCache(RedisConfig.SEAT_MAPS);
            assertThat(cache).isInstanceOf(TransactionAwareCacheDecorator.class);
            var delegate = (RedisCache) ((TransactionAwareCacheDecorator) cache).getTargetCache();
            var config = delegate.getCacheConfiguration();
            assertThat(config.getKeyPrefixFor(RedisConfig.SEAT_MAPS)).isEqualTo("seatmap:");
            assertThat(config.getAllowCacheNullValues()).isFalse();

            var seats = List.of(new SeatAvailability("A12", true));
            var values = config.getValueSerializationPair();
            var payload = values.write(seats);
            assertThat(UTF_8.decode(payload.asReadOnlyBuffer()).toString())
                .contains("\"seat\":\"A12\"").doesNotContain("@class", SeatAvailability.class.getName());
            assertThat(values.read(payload)).isEqualTo(seats);
            for (int attempt = 0; attempt < 50; attempt++) {
                assertThat(config.getTtlFunction().getTimeToLive(1L, seats))
                    .isBetween(Duration.ofMillis(1700), Duration.ofMillis(2300));
            }
        });
    }

    @Test
    void evictsAfterCommitAndSkipsRollbackEvenIfRedisIsUnavailable() throws SQLException {
        var database = mock(DataSource.class);
        var connection = mock(Connection.class);
        when(database.getConnection()).thenReturn(connection);
        var transaction = new TransactionTemplate(new DataSourceTransactionManager(database));
        when(redis.getConnection()).thenThrow(new RedisConnectionFailureException("Redis unavailable"));

        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            clearInvocations(redis);
            var event = new InventoryChanged(1);
            transaction.executeWithoutResult(status -> {
                context.publishEvent(event);
                status.setRollbackOnly();
            });
            verifyNoInteractions(redis);

            transaction.executeWithoutResult(status -> {
                context.publishEvent(event);
                verifyNoInteractions(redis);
            });
            verify(redis).getConnection();

            // The interceptor should suppress the cache exception independently of event dispatch.
            assertThatCode(() -> context.getBean(SeatMapInvalidation.class).invalidate(event))
                .doesNotThrowAnyException();
        });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(RedisSettings.class)
    @EnableTransactionManagement
    static class TestConfiguration {}
}
