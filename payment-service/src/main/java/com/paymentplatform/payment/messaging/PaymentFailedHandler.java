package com.paymentplatform.payment.messaging;

import com.paymentplatform.events.PaymentFailedEvent;
import com.paymentplatform.payment.service.PaymentService;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** The ledger refused a payment, for example for insufficient funds. */
@Component
class PaymentFailedHandler extends JsonLedgerEventHandler<PaymentFailedEvent> {

    private final PaymentService paymentService;

    /**
     * Registers for payment.failed events.
     * Delegates the work to PaymentService, so this class only translates the event.
     */
    PaymentFailedHandler(JsonMapper json, PaymentService paymentService) {
        super(json, PaymentFailedEvent.TYPE, PaymentFailedEvent.class);
        this.paymentService = paymentService;
    }

    /**
     * Marks the payment FAILED with the ledger's reason.
     * PaymentService then announces it on payment.events.
     */
    @Override
    protected void process(PaymentFailedEvent event) {
        paymentService.recordFailed(event.paymentId(), event.reason());
    }
}
