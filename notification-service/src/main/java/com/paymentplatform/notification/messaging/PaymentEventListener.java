package com.paymentplatform.notification.messaging;

import com.paymentplatform.common.messaging.EventMessage;
import com.paymentplatform.events.Topics;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Receives payment-service events and turns payment and refund outcomes into notifications.
 * Request events on the same topic, such as payment.requested, have no handler and are skipped.
 */
@Component
class PaymentEventListener {

    private final EventDispatcher dispatcher;

    /**
     * Receives the dispatcher that does the actual work.
     * Keeping this class thin means tests can call the dispatcher directly.
     */
    PaymentEventListener(EventDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    /**
     * Reads the event id and type from the Kafka headers and hands the event to the dispatcher.
     * If it throws, the shared error handler retries it, or sends it to payment.events-dlt if it can never work.
     */
    @KafkaListener(topics = Topics.PAYMENT)
    void onEvent(ConsumerRecord<String, String> record) {
        dispatcher.dispatch(EventMessage.from(record));
    }
}
