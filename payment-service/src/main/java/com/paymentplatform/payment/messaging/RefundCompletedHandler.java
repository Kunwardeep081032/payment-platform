package com.paymentplatform.payment.messaging;

import com.paymentplatform.events.RefundCompletedEvent;
import com.paymentplatform.payment.service.RefundService;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** The ledger returned the money for a refund. */
@Component
class RefundCompletedHandler extends JsonLedgerEventHandler<RefundCompletedEvent> {

    private final RefundService refundService;

    /**
     * Registers for refund.completed events.
     * Delegates the work to RefundService, so this class only translates the event.
     */
    RefundCompletedHandler(JsonMapper json, RefundService refundService) {
        super(json, RefundCompletedEvent.TYPE, RefundCompletedEvent.class);
        this.refundService = refundService;
    }

    /**
     * Marks the refund COMPLETED.
     * RefundService then announces it on payment.events.
     */
    @Override
    protected void process(RefundCompletedEvent event) {
        refundService.recordCompleted(event.refundId());
    }
}
