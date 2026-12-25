package com.paymentplatform.payment.service;

import com.paymentplatform.payment.domain.Payment;
import com.paymentplatform.payment.domain.PaymentRepository;
import com.paymentplatform.payment.domain.Refund;
import com.paymentplatform.payment.domain.RefundRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Application service (facade) for refunds: creates them, reads them and records the ledger's answer.
 * Whether a refund is allowed is decided by the {@link RefundRule} beans, not by this class.
 */
@Service
public class RefundService {

    private final PaymentRepository payments;
    private final RefundRepository refunds;
    private final List<RefundRule> rules;
    private final PaymentEventPublisher events;

    /**
     * Receives its collaborators through the constructor; Spring passes every RefundRule bean, in @Order.
     * Adding a rule therefore needs no change here.
     */
    public RefundService(PaymentRepository payments, RefundRepository refunds, List<RefundRule> rules,
                         PaymentEventPublisher events) {
        this.payments = payments;
        this.refunds = refunds;
        this.rules = rules;
        this.events = events;
    }

    /**
     * Creates a PENDING refund and asks the ledger to return the money, or returns the refund already made with
     * this key. Holds a lock on the payment throughout, so concurrent refunds cannot exceed it.
     */
    @Transactional
    public IdempotentResult<Refund> request(UUID paymentId, String idempotencyKey, NewRefund request) {
        Payment payment = payments.findByIdForUpdate(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));

        Optional<Refund> existing = refunds.findByPaymentIdAndIdempotencyKey(paymentId, idempotencyKey);
        if (existing.isPresent()) {
            if (!existing.get().matches(request.amount(), request.reason())) {
                throw new IdempotencyKeyReusedException();
            }
            return IdempotentResult.replayed(existing.get());
        }

        rules.forEach(rule -> rule.check(payment, request.amount()));
        // Flush now, so the trigger that reserves the amount runs here rather than at commit
        Refund refund = refunds.saveAndFlush(
                new Refund(paymentId, idempotencyKey, request.amount(), request.reason()));
        events.refundRequested(refund);
        return IdempotentResult.created(refund);
    }

    /**
     * Lists the refunds of a payment, oldest first.
     * Throws a 404 error if the payment does not exist, rather than returning an empty list.
     */
    @Transactional(readOnly = true)
    public List<Refund> list(UUID paymentId) {
        if (!payments.existsById(paymentId)) {
            throw new PaymentNotFoundException(paymentId);
        }
        return refunds.findByPaymentIdOrderByCreatedAtAsc(paymentId);
    }

    /**
     * Returns one refund of a payment.
     * Throws a 404 error if the refund does not exist or belongs to another payment.
     */
    @Transactional(readOnly = true)
    public Refund get(UUID paymentId, UUID refundId) {
        return refunds.findById(refundId)
                .filter(refund -> refund.getPaymentId().equals(paymentId))
                .orElseThrow(() -> new RefundNotFoundException(paymentId, refundId));
    }

    /**
     * Records that the ledger returned the money, and announces it.
     * Called once per ledger event; the event handler skips redelivered events.
     */
    @Transactional
    public void recordCompleted(UUID refundId) {
        Refund refund = requireForEvent(refundId);
        refund.complete();
        events.refundCompleted(refund, paymentOf(refund));
    }

    /**
     * Records that the ledger could not make the refund, and announces it.
     * The database trigger frees the reserved amount when the status changes to FAILED.
     */
    @Transactional
    public void recordFailed(UUID refundId, String reason) {
        Refund refund = requireForEvent(refundId);
        refund.fail(reason);
        events.refundFailed(refund, paymentOf(refund));
    }

    /**
     * Loads the payment a refund belongs to, for the users and currency its events name.
     * The foreign key guarantees it exists, so a missing payment is a bug.
     */
    private Payment paymentOf(Refund refund) {
        return payments.findById(refund.getPaymentId())
                .orElseThrow(() -> new IllegalStateException("Refund " + refund.getId() + " has no payment"));
    }

    /**
     * Loads the refund a ledger event is about.
     * A missing refund is a bug that retrying cannot fix, so it throws IllegalArgumentException (dead-letter topic).
     */
    private Refund requireForEvent(UUID refundId) {
        return refunds.findById(refundId)
                .orElseThrow(() -> new IllegalArgumentException("Ledger event for unknown refund " + refundId));
    }
}
