package com.paymentplatform.payment.messaging;

import com.paymentplatform.common.messaging.EventMessage;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Routes each ledger event to the handler for its type (a registry of strategies), at most once per event id.
 * The listener only receives messages; this class decides what they mean, so it can be tested without Kafka.
 */
@Component
public class LedgerEventDispatcher {

    private final Map<String, LedgerEventHandler> handlers;
    private final ProcessedEvents processedEvents;

    /**
     * Indexes every LedgerEventHandler bean by its event type.
     * Fails at startup if two handlers claim the same type, rather than picking one at random.
     */
    LedgerEventDispatcher(List<LedgerEventHandler> handlers, ProcessedEvents processedEvents) {
        this.handlers = handlers.stream()
                .collect(Collectors.toUnmodifiableMap(LedgerEventHandler::eventType, Function.identity()));
        this.processedEvents = processedEvents;
    }

    /**
     * Applies an event unless it was handled before; events with no handler are ignored.
     * Recording the id and applying the event share one transaction, so a crash between them is impossible.
     */
    @Transactional
    public void dispatch(EventMessage event) {
        if (!processedEvents.markProcessed(event.id())) {
            return;
        }
        LedgerEventHandler handler = handlers.get(event.type());
        if (handler != null) {
            handler.handle(event.payload());
        }
    }
}
