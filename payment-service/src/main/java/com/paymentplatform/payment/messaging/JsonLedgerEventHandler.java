package com.paymentplatform.payment.messaging;

import tools.jackson.databind.json.JsonMapper;

/**
 * Template method pattern: turns the JSON payload into the event record, then calls {@link #process}.
 * Subclasses only say what to do with the event, never how to parse it.
 */
abstract class JsonLedgerEventHandler<T> implements LedgerEventHandler {

    private final JsonMapper json;
    private final String eventType;
    private final Class<T> payloadType;

    /**
     * Stores the event type this handler accepts and the record its payload maps to.
     * Subclasses pass their event's TYPE constant and class.
     */
    protected JsonLedgerEventHandler(JsonMapper json, String eventType, Class<T> payloadType) {
        this.json = json;
        this.eventType = eventType;
        this.payloadType = payloadType;
    }

    /**
     * Returns the event type given to the constructor.
     * Final, so a subclass cannot claim a type that does not match its payload.
     */
    @Override
    public final String eventType() {
        return eventType;
    }

    /**
     * Parses the payload and passes the record to {@link #process}.
     * Invalid JSON throws a JacksonException, which the shared error handler sends straight to the dead-letter topic.
     */
    @Override
    public final void handle(String payload) {
        process(json.readValue(payload, payloadType));
    }

    /**
     * Applies the parsed event; the step each subclass fills in.
     * Runs in the dispatcher's transaction.
     */
    protected abstract void process(T event);
}
