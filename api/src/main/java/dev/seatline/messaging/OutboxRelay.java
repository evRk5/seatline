package dev.seatline.messaging;

import dev.seatline.config.KafkaTopics;
import lombok.RequiredArgsConstructor;

import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.context.annotation.*;
import dev.seatline.model.postgresql.OutboxRepository;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

@Configuration
@Profile("worker")
@RequiredArgsConstructor
class OutboxRelay {
    private final KafkaTopics topics;
    private final OutboxRepository outbox;
    private final KafkaTemplate<String,String> kafka;

    @Scheduled(fixedDelayString="${relay.delay-ms}") @Transactional(rollbackFor=Exception.class)
    public void publishNext() throws Exception {
        var pending=outbox.lockNextUnpublished();
        if (pending.isEmpty()) return;
        UUID id=pending.get();
        kafka.send(topics.confirmedTopic(),id.toString(),id.toString()).get(12,TimeUnit.SECONDS);
        outbox.markPublished(id);
    }

}
