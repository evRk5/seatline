package dev.seatline.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("seatline.kafka")
public record KafkaTopics(String confirmedTopic) {}
