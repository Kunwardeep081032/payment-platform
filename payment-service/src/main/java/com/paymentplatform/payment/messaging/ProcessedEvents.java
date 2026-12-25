package com.paymentplatform.payment.messaging;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Remembers which ledger events were handled. Kafka can deliver an event more than once; this makes that harmless. */
@Repository
class ProcessedEvents {

    private final JdbcClient jdbc;

    /**
     * Receives the JDBC client, which joins the same transaction as the JPA repositories.
     * So the event id and the changes it caused commit or roll back together.
     */
    ProcessedEvents(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Records an event id and returns true, or returns false if it was already recorded.
     * Must run inside the transaction that applies the event, or a crash could lose its effects.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    boolean markProcessed(UUID eventId) {
        return jdbc.sql("INSERT INTO processed_events (event_id) VALUES (:id) ON CONFLICT DO NOTHING")
                .param("id", eventId)
                .update() == 1;
    }
}
