package dev.seatline.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties("seatline.redis")
@Validated
public record RedisSettings(
    @Min(0) @Max(99) int seatMapJitterPercent,
    @NotBlank String holdAttemptPrefix
) {}
