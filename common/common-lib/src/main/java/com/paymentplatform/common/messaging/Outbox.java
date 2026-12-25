package com.paymentplatform.common.messaging;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

/** Saves events in the caller's transaction. {@link OutboxPublisher} sends them to Kafka afterwards. */
@Component
public class Outbox {

    private final JdbcClient jdbc;
    private final JsonMapper jsonMapper;

    public Outbox(JdbcClient jdbc, JsonMapper jsonMapper) {
        this.jdbc = jdbc;
        this.jsonMapper = jsonMapper;
    }

    /** Events with the same aggregate id are delivered in order. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void add(String eventType, UUID aggregateId, Object payload) {
        jdbc.sql("""
                        INSERT INTO outbox_events (event_type, aggregate_id, payload, created_at)
                        VALUES (:type, :aggregateId, CAST(:payload AS jsonb), clock_timestamp())
                        """)
                .param("type", eventType)
                .param("aggregateId", aggregateId)
                .param("payload", jsonMapper.writeValueAsString(payload))
                .update();
    }
}
