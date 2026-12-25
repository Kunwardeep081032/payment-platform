package com.paymentplatform.ledger;

import com.paymentplatform.common.messaging.EventMessage;
import com.paymentplatform.events.PaymentRequestedEvent;
import com.paymentplatform.events.RefundRequestedEvent;
import com.paymentplatform.events.UserRegisteredEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Handles each event once: its id is recorded in the same transaction as its effects. */
@Component
public class LedgerEventHandler {

    private final LedgerService ledgerService;
    private final LedgerRepository ledger;
    private final JsonMapper json;

    public LedgerEventHandler(LedgerService ledgerService, LedgerRepository ledger, JsonMapper json) {
        this.ledgerService = ledgerService;
        this.ledger = ledger;
        this.json = json;
    }

    @Transactional
    public void handle(EventMessage event) {
        if (!ledger.markProcessed(event.id())) {
            return;
        }
        switch (event.type()) {
            case UserRegisteredEvent.TYPE ->
                    ledgerService.openWallet(json.readValue(event.payload(), UserRegisteredEvent.class).userId());
            case PaymentRequestedEvent.TYPE ->
                    ledgerService.pay(json.readValue(event.payload(), PaymentRequestedEvent.class));
            case RefundRequestedEvent.TYPE ->
                    ledgerService.refund(json.readValue(event.payload(), RefundRequestedEvent.class));
            default -> {
                // Other events on these topics do not concern the ledger
            }
        }
    }
}
