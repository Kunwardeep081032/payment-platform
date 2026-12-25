package com.paymentplatform.common.messaging;

import com.paymentplatform.events.EventHeaders;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** An event as it travels through Kafka: a JSON payload, with the id and type in headers. */
public record EventMessage(UUID id, String type, String payload) {

    private static final String ID_HEADER = EventHeaders.ID;
    private static final String TYPE_HEADER = EventHeaders.TYPE;

    public static EventMessage from(ConsumerRecord<String, String> record) {
        return new EventMessage(
                UUID.fromString(header(record, ID_HEADER)), header(record, TYPE_HEADER), record.value());
    }

    ProducerRecord<String, String> toRecord(String topic, String key) {
        ProducerRecord<String, String> record = new ProducerRecord<>(topic, key, payload);
        record.headers().add(ID_HEADER, id.toString().getBytes(StandardCharsets.UTF_8));
        record.headers().add(TYPE_HEADER, type.getBytes(StandardCharsets.UTF_8));
        return record;
    }

    private static String header(ConsumerRecord<String, String> record, String name) {
        Header header = record.headers().lastHeader(name);
        if (header == null) {
            throw new IllegalArgumentException("Event has no " + name + " header");
        }
        return new String(header.value(), StandardCharsets.UTF_8);
    }
}
