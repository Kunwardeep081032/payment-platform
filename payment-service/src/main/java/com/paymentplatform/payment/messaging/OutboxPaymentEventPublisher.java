package com.paymentplatform.payment.messaging;

import com.paymentplatform.common.messaging.Outbox;
import com.paymentplatform.events.PaymentCompletedEvent;
import com.paymentplatform.events.PaymentFailedEvent;
import com.paymentplatform.events.PaymentRequestedEvent;
import com.paymentplatform.events.RefundCompletedEvent;
import com.paymentplatform.events.RefundFailedEvent;
import com.paymentplatform.events.RefundRequestedEvent;
import com.paymentplatform.payment.domain.Payment;
import com.paymentplatform.payment.domain.Refund;
import com.paymentplatform.payment.service.PaymentEventPublisher;
import org.springframework.stereotype.Component;

/**
 * Adapter that implements the service's PaymentEventPublisher port with the transactional outbox.
 * Events go to payment.events (platform.outbox.topic). Each is keyed by payment id, so events about one payment,
 * refunds included, reach consumers in order.
 */
@Component
class OutboxPaymentEventPublisher implements PaymentEventPublisher {

    private final Outbox outbox;

    /**
     * Receives the shared outbox from common-lib.
     * The outbox saves events in the caller's transaction and publishes them to Kafka afterwards.
     */
    OutboxPaymentEventPublisher(Outbox outbox) {
        this.outbox = outbox;
    }

    /**
     * Saves payment.requested, which the ledger acts on.
     * Maps the entity to the shared event record, so the entity never leaves this service.
     */
    @Override
    public void paymentRequested(Payment payment) {
        outbox.add(PaymentRequestedEvent.TYPE, payment.getId(), new PaymentRequestedEvent(
                payment.getId(), payment.getPayerId(), payment.getPayeeId(), payment.getAmount(),
                payment.getCurrency()));
    }

    /**
     * Saves payment.completed for notification-service.
     * The ledger ignores it, since it already knows the outcome.
     */
    @Override
    public void paymentCompleted(Payment payment) {
        outbox.add(PaymentCompletedEvent.TYPE, payment.getId(), new PaymentCompletedEvent(
                payment.getId(), payment.getPayerId(), payment.getPayeeId(), payment.getAmount(),
                payment.getCurrency()));
    }

    /**
     * Saves payment.failed, with the ledger's reason, for notification-service.
     * The ledger ignores it, since it already knows the outcome.
     */
    @Override
    public void paymentFailed(Payment payment) {
        outbox.add(PaymentFailedEvent.TYPE, payment.getId(), new PaymentFailedEvent(
                payment.getId(), payment.getPayerId(), payment.getPayeeId(), payment.getAmount(),
                payment.getCurrency(), payment.getFailureReason()));
    }

    /**
     * Saves refund.requested, which the ledger acts on.
     * Keyed by payment id, so it can never overtake the payment's own events.
     */
    @Override
    public void refundRequested(Refund refund) {
        outbox.add(RefundRequestedEvent.TYPE, refund.getPaymentId(),
                new RefundRequestedEvent(refund.getId(), refund.getPaymentId(), refund.getAmount()));
    }

    /**
     * Saves refund.completed for notification-service.
     * Names both users and the currency, taken from the payment.
     */
    @Override
    public void refundCompleted(Refund refund, Payment payment) {
        outbox.add(RefundCompletedEvent.TYPE, refund.getPaymentId(), new RefundCompletedEvent(
                refund.getId(), refund.getPaymentId(), payment.getPayerId(), payment.getPayeeId(),
                refund.getAmount(), payment.getCurrency()));
    }

    /**
     * Saves refund.failed, with the ledger's reason, for notification-service.
     * Unlike the ledger's copy, it names both users and the currency, so the payee can be told.
     */
    @Override
    public void refundFailed(Refund refund, Payment payment) {
        outbox.add(RefundFailedEvent.TYPE, refund.getPaymentId(), new RefundFailedEvent(
                refund.getId(), refund.getPaymentId(), refund.getAmount(), refund.getFailureReason(),
                payment.getPayerId(), payment.getPayeeId(), payment.getCurrency()));
    }
}
