package com.paymentplatform.notification.messaging;

import com.paymentplatform.common.messaging.EventMessage;
import com.paymentplatform.events.Topics;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Receives the workers' delivery reports, to update each notification's status.
 * A separate listener, so reports are applied even while payment events are being retried.
 */
@Component
class DeliveryReportListener {

    private final EventDispatcher dispatcher;

    /**
     * Receives the dispatcher that does the actual work.
     * Keeping this class thin means tests can call the dispatcher directly.
     */
    DeliveryReportListener(EventDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    /**
     * Reads the event id and type from the Kafka headers and hands the report to the dispatcher.
     * If it throws, the shared error handler retries it, or sends it to notification.delivery-dlt.
     */
    @KafkaListener(topics = Topics.NOTIFICATION_DELIVERY)
    void onReport(ConsumerRecord<String, String> record) {
        dispatcher.dispatch(EventMessage.from(record));
    }
}
