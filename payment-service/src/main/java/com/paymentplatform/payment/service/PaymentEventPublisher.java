package com.paymentplatform.payment.service;

import com.paymentplatform.payment.domain.Payment;
import com.paymentplatform.payment.domain.Refund;

/**
 * Port for the events this service announces. The services depend on this interface, not on Kafka or the outbox
 * (dependency inversion), so the way events are delivered can change without touching business code.
 * Every method must be called inside the transaction that changed the data, so data and event commit together.
 */
public interface PaymentEventPublisher {

    /**
     * Asks the ledger to move the money for a new payment.
     * Published once, when the payment is first created.
     */
    void paymentRequested(Payment payment);

    /**
     * Announces that the money moved, for notification-service and anyone else interested.
     * Published after the ledger's answer has been recorded on the payment.
     */
    void paymentCompleted(Payment payment);

    /**
     * Announces that the ledger refused the payment, with its reason.
     * Published after the failure has been recorded on the payment.
     */
    void paymentFailed(Payment payment);

    /**
     * Asks the ledger to move the money back for a new refund.
     * Published once, when the refund is first created.
     */
    void refundRequested(Refund refund);

    /**
     * Announces that the money was returned to the payer.
     * Takes the payment too, because the event names the payer, the payee and the currency.
     */
    void refundCompleted(Refund refund, Payment payment);

    /**
     * Announces that the ledger could not make the refund, with its reason.
     * Takes the payment too, so the event names both users; the reserved amount is already free again.
     */
    void refundFailed(Refund refund, Payment payment);
}
