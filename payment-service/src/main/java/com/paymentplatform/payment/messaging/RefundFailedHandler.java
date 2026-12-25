package com.paymentplatform.payment.messaging;

import com.paymentplatform.events.RefundFailedEvent;
import com.paymentplatform.payment.service.RefundService;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** The ledger could not make a refund, usually because the payee no longer has the money. */
@Component
class RefundFailedHandler extends JsonLedgerEventHandler<RefundFailedEvent> {

    private final RefundService refundService;

    /**
     * Registers for refund.failed events.
     * Delegates the work to RefundService, so this class only translates the event.
     */
    RefundFailedHandler(JsonMapper json, RefundService refundService) {
        super(json, RefundFailedEvent.TYPE, RefundFailedEvent.class);
        this.refundService = refundService;
    }

    /**
     * Marks the refund FAILED with the ledger's reason, which frees the amount for another refund.
     * RefundService then announces it on payment.events.
     */
    @Override
    protected void process(RefundFailedEvent event) {
        refundService.recordFailed(event.refundId(), event.reason());
    }
}
