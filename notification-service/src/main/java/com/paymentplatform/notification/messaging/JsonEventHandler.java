package com.paymentplatform.notification.messaging;

import com.paymentplatform.common.messaging.EventMessage;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;
import java.util.function.BiConsumer;

/**
 * An EventHandler built from parts: an event type, the record its JSON maps to, and what to do with it.
 * Composition instead of one subclass per event: {@link EventHandlers} wires each handler in a few lines.
 */
final class JsonEventHandler<T> implements EventHandler {

    private final JsonMapper json;
    private final String eventType;
    private final Class<T> payloadType;
    private final BiConsumer<UUID, T> action;

    /**
     * Stores the parts the handler is made of.
     * The action receives the event id as well, which notifications record as their source.
     */
    JsonEventHandler(JsonMapper json, String eventType, Class<T> payloadType, BiConsumer<UUID, T> action) {
        this.json = json;
        this.eventType = eventType;
        this.payloadType = payloadType;
        this.action = action;
    }

    /**
     * Returns the event type given to the constructor.
     * The dispatcher indexes handlers by it.
     */
    @Override
    public String eventType() {
        return eventType;
    }

    /**
     * Parses the payload into the record and runs the action.
     * Invalid JSON throws a JacksonException, which the shared error handler sends straight to the dead-letter topic.
     */
    @Override
    public void handle(EventMessage event) {
        action.accept(event.id(), json.readValue(event.payload(), payloadType));
    }
}
