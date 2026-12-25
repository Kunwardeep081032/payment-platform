package com.paymentplatform.payment.messaging;

import com.paymentplatform.common.messaging.EventMessage;
import com.paymentplatform.events.Topics;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Receives the ledger's answers to payment and refund requests from Kafka. */
@Component
class LedgerEventListener {

    private final LedgerEventDispatcher dispatcher;

    /**
     * Receives the dispatcher that does the actual work.
     * Keeping this class thin means tests can call the dispatcher directly.
     */
    LedgerEventListener(LedgerEventDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    /**
     * Reads the event id and type from the Kafka headers and hands the event to the dispatcher.
     * If it throws, the shared error handler retries it, or sends it to ledger.events-dlt if it can never work.
     */
    @KafkaListener(topics = Topics.LEDGER)
    void onEvent(ConsumerRecord<String, String> record) {
        dispatcher.dispatch(EventMessage.from(record));
    }
}
