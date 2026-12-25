package com.paymentplatform.ledger;

import com.paymentplatform.common.messaging.EventMessage;
import com.paymentplatform.events.Topics;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class LedgerEventListener {

    private final LedgerEventHandler handler;

    public LedgerEventListener(LedgerEventHandler handler) {
        this.handler = handler;
    }

    @KafkaListener(topics = {Topics.USER, Topics.PAYMENT})
    void onEvent(ConsumerRecord<String, String> record) {
        handler.handle(EventMessage.from(record));
    }
}
