package com.paymentplatform.common.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.KafkaException;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Sends saved events to Kafka, oldest first. An event can be sent twice if the process stops
 * before its transaction commits, so consumers must ignore event ids they have already handled.
 */
@Component
@ConditionalOnProperty(name = "platform.outbox.publisher-enabled", matchIfMissing = true)
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);
    private static final long LOCK_ID = 7_201_001;

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final TransactionTemplate transaction;
    private final String topic;
    private final OutboxTopicRouter router;

    /**
     * Uses the service's OutboxTopicRouter bean if it has one; otherwise every event goes to platform.outbox.topic.
     * So services with a single topic need no router and no change.
     */
    public OutboxPublisher(JdbcClient jdbc, KafkaTemplate<String, String> kafka,
                           PlatformTransactionManager transactionManager,
                           @Value("${platform.outbox.topic}") String topic,
                           ObjectProvider<OutboxTopicRouter> router) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.transaction = new TransactionTemplate(transactionManager);
        this.topic = topic;
        this.router = router.getIfAvailable(() -> (eventType, defaultTopic) -> defaultTopic);
    }

    @Scheduled(fixedDelayString = "${platform.outbox.poll-interval-ms:500}")
    void publish() {
        transaction.executeWithoutResult(status -> publishBatch());
    }

    private void publishBatch() {
        // Only one instance publishes at a time, otherwise events could overtake each other
        if (!jdbc.sql("SELECT pg_try_advisory_xact_lock(:id)").param("id", LOCK_ID).query(Boolean.class).single()) {
            return;
        }
        for (PendingEvent event : nextEvents()) {
            if (!send(event)) {
                return;
            }
            jdbc.sql("UPDATE outbox_events SET published_at = now() WHERE id = :id")
                    .param("id", event.message().id()).update();
        }
    }

    private List<PendingEvent> nextEvents() {
        return jdbc.sql("""
                        SELECT id, event_type, aggregate_id, payload::text AS payload
                        FROM outbox_events
                        WHERE published_at IS NULL
                        ORDER BY created_at
                        LIMIT 100
                        """)
                .query((rs, row) -> new PendingEvent(
                        rs.getObject("aggregate_id", UUID.class).toString(),
                        new EventMessage(rs.getObject("id", UUID.class), rs.getString("event_type"),
                                rs.getString("payload"))))
                .list();
    }

    private boolean send(PendingEvent event) {
        try {
            String destination = router.topicFor(event.message().type(), topic);
            kafka.send(event.message().toRecord(destination, event.key())).get(15, TimeUnit.SECONDS);
            return true;
        } catch (KafkaException | ExecutionException | TimeoutException e) {
            log.warn("Could not publish event {}, will retry: {}", event.message().id(), e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return false;
    }

    private record PendingEvent(String key, EventMessage message) {
    }
}
