package com.paymentplatform.workers.messaging;

import com.paymentplatform.events.EventHeaders;
import com.paymentplatform.events.NotificationFailedEvent;
import com.paymentplatform.events.NotificationSentEvent;
import com.paymentplatform.events.Topics;
import com.paymentplatform.workers.delivery.DeliveryReporter;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Adapter that implements the DeliveryReporter port by publishing to notification.delivery.
 * Workers have no database and so no outbox: reports are sent directly, and the send is awaited, so a failed
 * report fails the request, Kafka redelivers it, and the deduplicator turns it into a repeated report.
 */
@Component
class KafkaDeliveryReporter implements DeliveryReporter {

    private final KafkaTemplate<String, String> kafka;
    private final JsonMapper json;

    /**
     * Receives the Kafka producer and the JSON mapper.
     * The same headers as every other service's events are written, so notification-service reads them as usual.
     */
    KafkaDeliveryReporter(KafkaTemplate<String, String> kafka, JsonMapper json) {
        this.kafka = kafka;
        this.json = json;
    }

    /**
     * Publishes notification.sent, stamped with the current time.
     * Keyed by notification id, so reports about one notification stay in order.
     */
    @Override
    public void sent(UUID notificationId, int attempts) {
        publish(NotificationSentEvent.TYPE, notificationId,
                new NotificationSentEvent(notificationId, attempts, Instant.now().truncatedTo(ChronoUnit.MICROS)));
    }

    /**
     * Publishes notification.failed with the reason.
     * Keyed by notification id, so reports about one notification stay in order.
     */
    @Override
    public void failed(UUID notificationId, int attempts, String error) {
        publish(NotificationFailedEvent.TYPE, notificationId, new NotificationFailedEvent(notificationId, attempts,
                error));
    }

    /**
     * Sends one report with a new event id and waits until Kafka accepts it.
     * Throws if Kafka does not accept it in time, so the caller's request is retried.
     */
    private void publish(String type, UUID notificationId, Object payload) {
        ProducerRecord<String, String> record = new ProducerRecord<>(Topics.NOTIFICATION_DELIVERY,
                notificationId.toString(), json.writeValueAsString(payload));
        record.headers().add(EventHeaders.ID, UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
        record.headers().add(EventHeaders.TYPE, type.getBytes(StandardCharsets.UTF_8));
        try {
            kafka.send(record).get(10, TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("Could not publish delivery report for " + notificationId, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while publishing delivery report", e);
        }
    }
}
