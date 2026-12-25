package com.paymentplatform.payment.service;

import com.paymentplatform.payment.domain.Payment;

import java.math.BigDecimal;

/**
 * One condition a refund must meet. RefundService runs every rule, in @Order, before it creates a refund.
 * Strategy pattern, and open/closed: a new rule, such as a time limit, is a new class; no existing code changes.
 */
public interface RefundRule {

    /**
     * Checks the refund against the payment, which the caller has locked.
     * Throws {@link RefundNotAllowedException} to refuse it; returns normally to allow it.
     */
    void check(Payment payment, BigDecimal amount);
}
