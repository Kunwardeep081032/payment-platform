package com.paymentplatform.notification.messaging;

import com.paymentplatform.common.messaging.EventMessage;
import com.paymentplatform.events.Topics;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Receives user-service events, to keep contact details up to date.
 * A separate listener from payments, so a slow or retrying payment event never holds up contact updates.
 */
@Component
class UserEventListener {

    private final EventDispatcher dispatcher;

    /**
     * Receives the dispatcher that does the actual work.
     * Keeping this class thin means tests can call the dispatcher directly.
     */
    UserEventListener(EventDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    /**
     * Reads the event id and type from the Kafka headers and hands the event to the dispatcher.
     * If it throws, the shared error handler retries it, or sends it to user.events-dlt if it can never work.
     */
    @KafkaListener(topics = Topics.USER)
    void onEvent(ConsumerRecord<String, String> record) {
        dispatcher.dispatch(EventMessage.from(record));
    }
}
