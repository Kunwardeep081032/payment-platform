package com.paymentplatform.workers.messaging;

import com.paymentplatform.events.EventHeaders;
import com.paymentplatform.events.NotificationRequestedEvent;
import com.paymentplatform.events.Topics;
import com.paymentplatform.workers.delivery.DeliveryWorker;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * The email, SMS and push workers: one Kafka listener per channel topic. Separate listeners run on separate
 * consumers, so a slow mail server never delays SMS or push.
 */
@Component
class NotificationRequestListener {

    private static final Set<String> REQUEST_TYPES = Set.of(NotificationRequestedEvent.EMAIL_TYPE,
            NotificationRequestedEvent.SMS_TYPE, NotificationRequestedEvent.PUSH_TYPE);

    private final DeliveryWorker worker;
    private final JsonMapper json;

    /**
     * Receives the delivery worker and the JSON mapper.
     * This class only turns Kafka records into requests; the worker does the delivering.
     */
    NotificationRequestListener(DeliveryWorker worker, JsonMapper json) {
        this.worker = worker;
        this.json = json;
    }

    /**
     * The email worker: delivers requests from notification.email.
     * When delivery is given up, the request moves to notification.email-dlt.
     */
    @KafkaListener(topics = Topics.NOTIFICATION_EMAIL)
    void onEmail(ConsumerRecord<String, String> record) {
        handle(record);
    }

    /**
     * The SMS worker: delivers requests from notification.sms.
     * When delivery is given up, the request moves to notification.sms-dlt.
     */
    @KafkaListener(topics = Topics.NOTIFICATION_SMS)
    void onSms(ConsumerRecord<String, String> record) {
        handle(record);
    }

    /**
     * The push worker: delivers requests from notification.push.
     * When delivery is given up, the request moves to notification.push-dlt.
     */
    @KafkaListener(topics = Topics.NOTIFICATION_PUSH)
    void onPush(ConsumerRecord<String, String> record) {
        handle(record);
    }

    /**
     * Parses a notification request and hands it to the worker; other event types are skipped.
     * A missing type header is a malformed message, so it throws IllegalArgumentException (dead-letter topic).
     */
    private void handle(ConsumerRecord<String, String> record) {
        Header type = record.headers().lastHeader(EventHeaders.TYPE);
        if (type == null) {
            throw new IllegalArgumentException("Event has no " + EventHeaders.TYPE + " header");
        }
        if (REQUEST_TYPES.contains(new String(type.value(), StandardCharsets.UTF_8))) {
            worker.deliver(json.readValue(record.value(), NotificationRequestedEvent.class));
        }
    }
}
