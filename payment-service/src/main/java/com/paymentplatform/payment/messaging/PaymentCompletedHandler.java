package com.paymentplatform.payment.messaging;

import com.paymentplatform.events.PaymentCompletedEvent;
import com.paymentplatform.payment.service.PaymentService;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** The ledger moved the money for a payment. */
@Component
class PaymentCompletedHandler extends JsonLedgerEventHandler<PaymentCompletedEvent> {

    private final PaymentService paymentService;

    /**
     * Registers for payment.completed events.
     * Delegates the work to PaymentService, so this class only translates the event.
     */
    PaymentCompletedHandler(JsonMapper json, PaymentService paymentService) {
        super(json, PaymentCompletedEvent.TYPE, PaymentCompletedEvent.class);
        this.paymentService = paymentService;
    }

    /**
     * Marks the payment COMPLETED.
     * PaymentService then announces it on payment.events.
     */
    @Override
    protected void process(PaymentCompletedEvent event) {
        paymentService.recordCompleted(event.paymentId());
    }
}
