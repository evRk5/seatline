package dev.seatline.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
@Profile("worker")
class ConsumerRecovery {
    @Bean
    KafkaAdmin.NewTopics bookingTopics(@Value("${seatline.kafka.confirmed-topic}") String confirmed,
            @Value("${seatline.kafka.dead-letter-topic}") String deadLetter,
            @Value("${seatline.kafka.partitions}") int partitions,
            @Value("${seatline.kafka.replication-factor}") short replicas) {
        return new KafkaAdmin.NewTopics(new NewTopic(confirmed, partitions, replicas),
            new NewTopic(deadLetter, partitions, replicas));
    }

    @Bean
    DefaultErrorHandler ticketErrors(KafkaTemplate<String,String> kafka,
            @Value("${seatline.kafka.dead-letter-topic}") String deadLetter,
            @Value("${seatline.kafka.retry-delay-ms}") long delay,
            @Value("${seatline.kafka.max-retries}") int retries) {
        if (delay < 0 || retries < 0) throw new IllegalArgumentException("Retry settings must be nonnegative");
        var recoverer = new DeadLetterPublishingRecoverer(kafka,
            (record, failure) -> new TopicPartition(deadLetter, record.partition()));
        recoverer.setFailIfSendResultIsError(true);
        var handler = new DefaultErrorHandler(recoverer, new FixedBackOff(delay, retries));
        handler.addNotRetryableExceptions(IllegalArgumentException.class);
        return handler;
    }
}
