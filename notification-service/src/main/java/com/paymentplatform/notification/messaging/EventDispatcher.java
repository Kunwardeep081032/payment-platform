package com.paymentplatform.notification.messaging;

import com.paymentplatform.common.messaging.EventMessage;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Routes each incoming event to the handler for its type (a registry of strategies), at most once per event id.
 * The listeners only receive messages; this class decides what they mean, so it can be tested without Kafka.
 */
@Component
public class EventDispatcher {

    private final Map<String, EventHandler> handlers;
    private final ProcessedEvents processedEvents;

    /**
     * Indexes every EventHandler bean by its event type.
     * Fails at startup if two handlers claim the same type, rather than picking one at random.
     */
    EventDispatcher(List<EventHandler> handlers, ProcessedEvents processedEvents) {
        this.handlers = handlers.stream()
                .collect(Collectors.toUnmodifiableMap(EventHandler::eventType, Function.identity()));
        this.processedEvents = processedEvents;
    }

    /**
     * Applies an event unless it was handled before; events with no handler are ignored.
     * Recording the id and applying the event share one transaction, so a crash between them is impossible.
     */
    @Transactional
    public void dispatch(EventMessage event) {
        EventHandler handler = handlers.get(event.type());
        if (handler == null || !processedEvents.markProcessed(event.id())) {
            return;
        }
        handler.handle(event);
    }
}
