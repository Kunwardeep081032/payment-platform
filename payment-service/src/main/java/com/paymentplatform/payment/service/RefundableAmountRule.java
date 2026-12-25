package com.paymentplatform.payment.service;

import com.paymentplatform.payment.domain.Payment;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** Refunds of one payment, pending ones included, may not add up to more than the payment. */
@Component
@Order(2)
class RefundableAmountRule implements RefundRule {

    /**
     * Refuses the refund if it is larger than what is left to refund.
     * A database constraint enforces the same limit, in case this check is ever bypassed.
     */
    @Override
    public void check(Payment payment, BigDecimal amount) {
        BigDecimal left = payment.refundableAmount();
        if (amount.compareTo(left) > 0) {
            throw new RefundNotAllowedException("Refund exceeds the amount left to refund: "
                    + left.stripTrailingZeros().toPlainString() + " " + payment.getCurrency());
        }
    }
}
