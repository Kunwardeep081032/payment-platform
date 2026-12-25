package com.paymentplatform.common.messaging;

import com.paymentplatform.payment.PaymentServiceApplication;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The outbox publisher against the real outbox table, with Kafka replaced by a mock so sends can be made to fail.
 * The publisher is built by hand (it is switched off in tests); rows are committed, so each test removes its own.
 */
@SpringBootTest(classes = PaymentServiceApplication.class)
class OutboxPublisherTests {

    @Autowired
    JdbcClient jdbc;
    @Autowired
    PlatformTransactionManager transactionManager;

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
    private OutboxPublisher publisher;

    private final List<UUID> added = new ArrayList<>();

    /**
     * Marks any events left by other tests as published, and builds the publisher with the mock Kafka.
     * So each test sees only its own events; no topic router, so everything goes to payment.events.
     */
    @BeforeEach
    void startClean() {
        jdbc.sql("UPDATE outbox_events SET published_at = now() WHERE published_at IS NULL").update();
        publisher = new OutboxPublisher(jdbc, kafka, transactionManager, "payment.events",
                new StaticListableBeanFactory().getBeanProvider(OutboxTopicRouter.class));
    }

    /**
     * Removes the events this test added.
     * The database is shared by every test in the run.
     */
    @AfterEach
    void removeEvents() {
        added.forEach(id -> jdbc.sql("DELETE FROM outbox_events WHERE id = ?").param(id).update());
    }

    /**
     * Every waiting event is sent, oldest first, and then marked as published.
     * A second run finds nothing left to send.
     */
    @Test
    void sendsEventsInOrderAndMarksThemPublished() {
        UUID first = saveEvent(), second = saveEvent(), third = saveEvent();
        when(kafka.send(any(ProducerRecord.class))).thenReturn(acknowledged());

        assertThat(publishBatch()).isEqualTo(3);

        assertThat(sentIds()).containsExactly(first, second, third);
        assertThat(unpublished()).isEmpty();
        assertThat(publishBatch()).isZero();
    }

    /**
     * When one send fails, it and every later event stay unpublished, even ones Kafka accepted.
     * So nothing is ever skipped: the next run sends them again, and consumers ignore the duplicates.
     */
    @Test
    void stopsAtTheFirstFailedSendAndRetriesTheRestLater() {
        UUID first = saveEvent(), second = saveEvent(), third = saveEvent();
        when(kafka.send(any(ProducerRecord.class)))
                .thenReturn(acknowledged(), CompletableFuture.failedFuture(new RuntimeException("broker down")),
                        acknowledged());

        assertThat(publishBatch()).isEqualTo(1);
        assertThat(unpublished()).containsExactly(second, third);

        reset(kafka);
        when(kafka.send(any(ProducerRecord.class))).thenReturn(acknowledged());
        assertThat(publishBatch()).isEqualTo(2);
        assertThat(sentIds()).containsExactly(second, third);
        assertThat(unpublished()).isEmpty();
    }

    /**
     * Saves one event as a business transaction would and returns its id.
     * Spaced a millisecond apart, so the oldest-first order is unambiguous.
     */
    private UUID saveEvent() {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                        INSERT INTO outbox_events (id, event_type, aggregate_id, payload, created_at)
                        VALUES (?, 'test.event', ?, '{}'::jsonb, clock_timestamp() + make_interval(secs => ? / 1000.0))
                        """)
                .params(id, UUID.randomUUID(), added.size()).update();
        added.add(id);
        return id;
    }

    /**
     * Runs one publisher batch in a transaction, as the scheduler does.
     * Returns how many events were marked as published.
     */
    private int publishBatch() {
        return new TransactionTemplate(transactionManager).execute(status -> publisher.publishBatch());
    }

    /**
     * Lists the ids of this test's events that are still waiting, oldest first.
     * Ignores events from other tests.
     */
    private List<UUID> unpublished() {
        return jdbc.sql("SELECT id FROM outbox_events WHERE published_at IS NULL ORDER BY created_at")
                .query(UUID.class).list().stream().filter(added::contains).toList();
    }

    /**
     * Returns the event ids of the records handed to Kafka, in the order they were sent.
     * The id travels in the event-id header.
     */
    @SuppressWarnings("unchecked")
    private List<UUID> sentIds() {
        ArgumentCaptor<ProducerRecord<String, String>> records = ArgumentCaptor.forClass(ProducerRecord.class);
        verify(kafka, times(countSends())).send(records.capture());
        return records.getAllValues().stream()
                .map(r -> UUID.fromString(new String(r.headers().lastHeader("event-id").value())))
                .toList();
    }

    /**
     * Counts how many records were handed to the mock so far.
     * Used by sentIds to verify the exact number of calls.
     */
    private int countSends() {
        return (int) org.mockito.Mockito.mockingDetails(kafka).getInvocations().stream()
                .filter(i -> i.getMethod().getName().equals("send")).count();
    }

    /**
     * A send that Kafka has already acknowledged.
     * The publisher only checks for success, not the result's contents.
     */
    private static CompletableFuture acknowledged() {
        return CompletableFuture.completedFuture(null);
    }
}
