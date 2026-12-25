package com.paymentplatform.payment.service;

import com.paymentplatform.payment.domain.Payment;
import com.paymentplatform.payment.domain.ProcessingStatus;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** Only money that actually moved can be returned. Runs first: the other rules assume a completed payment. */
@Component
@Order(1)
class CompletedPaymentRule implements RefundRule {

    /**
     * Refuses the refund unless the ledger has completed the payment.
     * Pending payments may still fail, and failed ones moved no money.
     */
    @Override
    public void check(Payment payment, BigDecimal amount) {
        if (payment.getStatus() != ProcessingStatus.COMPLETED) {
            throw new RefundNotAllowedException("Only completed payments can be refunded");
        }
    }
}
