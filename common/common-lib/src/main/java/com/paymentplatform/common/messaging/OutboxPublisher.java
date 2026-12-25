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

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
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
    static final int BATCH_SIZE = 100;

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

    /**
     * Publishes waiting events every poll interval, and keeps going without pausing while full batches remain.
     * So a burst of events drains at Kafka speed instead of one batch per interval.
     */
    @Scheduled(fixedDelayString = "${platform.outbox.poll-interval-ms:500}")
    void publish() {
        int published;
        do {
            published = transaction.execute(status -> publishBatch());
        } while (published == BATCH_SIZE);
    }

    /**
     * Sends one batch and marks the events that Kafka acknowledged; returns how many were marked.
     * All sends are started before waiting for any, so the batch costs about one round trip, not one per event.
     */
    int publishBatch() {
        // Only one instance publishes at a time, otherwise events could overtake each other
        if (!jdbc.sql("SELECT pg_try_advisory_xact_lock(:id)").param("id", LOCK_ID).query(Boolean.class).single()) {
            return 0;
        }
        List<PendingEvent> events = nextEvents();
        // The producer is idempotent, so records sent in this order reach each partition in this order
        List<CompletableFuture<?>> sends = new ArrayList<>(events.size());
        for (PendingEvent event : events) {
            sends.add(send(event));
        }
        List<UUID> acknowledged = acknowledgedPrefix(events, sends);
        if (!acknowledged.isEmpty()) {
            jdbc.sql("UPDATE outbox_events SET published_at = now() WHERE id = ANY(:ids)")
                    .param("ids", acknowledged.toArray(UUID[]::new)).update();
        }
        return acknowledged.size();
    }

    /**
     * Loads the oldest unpublished events, up to one batch.
     * Uses the partial index on unpublished events, so it stays fast as the table grows.
     */
    private List<PendingEvent> nextEvents() {
        return jdbc.sql("""
                        SELECT id, event_type, aggregate_id, payload::text AS payload
                        FROM outbox_events
                        WHERE published_at IS NULL
                        ORDER BY created_at
                        LIMIT :limit
                        """)
                .param("limit", BATCH_SIZE)
                .query((rs, row) -> new PendingEvent(
                        rs.getObject("aggregate_id", UUID.class).toString(),
                        new EventMessage(rs.getObject("id", UUID.class), rs.getString("event_type"),
                                rs.getString("payload"))))
                .list();
    }

    /**
     * Starts sending one event to its topic, without waiting for Kafka.
     * A send that cannot even start (e.g. serialization) is returned as an already failed future.
     */
    private CompletableFuture<?> send(PendingEvent event) {
        try {
            String destination = router.topicFor(event.message().type(), topic);
            return kafka.send(event.message().toRecord(destination, event.key()));
        } catch (KafkaException e) {
            return CompletableFuture.failedFuture(e);
        }
    }

    /**
     * Waits for the sends in order and returns the ids up to the first failure.
     * Events after a failure are sent again next time even if Kafka took them: a duplicate, never a gap, and
     * consumers ignore duplicates.
     */
    private List<UUID> acknowledgedPrefix(List<PendingEvent> events, List<CompletableFuture<?>> sends) {
        List<UUID> acknowledged = new ArrayList<>(events.size());
        for (int i = 0; i < events.size(); i++) {
            UUID id = events.get(i).message().id();
            try {
                sends.get(i).get(15, TimeUnit.SECONDS);
                acknowledged.add(id);
            } catch (ExecutionException | TimeoutException e) {
                log.warn("Could not publish event {}, will retry: {}", id, e.getMessage());
                break;
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return acknowledged;
    }

    private record PendingEvent(String key, EventMessage message) {
    }
}
