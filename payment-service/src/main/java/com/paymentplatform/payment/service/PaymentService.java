package com.paymentplatform.payment.service;

import com.paymentplatform.common.web.ApiException;
import com.paymentplatform.payment.domain.Payment;
import com.paymentplatform.payment.domain.PaymentRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/**
 * Application service (facade) for payments: creates them, reads them and records the ledger's answer.
 * Business rules live in {@link Payment}; this class only coordinates the repository and the events.
 */
@Service
public class PaymentService {

    private final PaymentRepository payments;
    private final PaymentEventPublisher events;

    /**
     * Receives its collaborators through the constructor (dependency injection).
     * Depends on the PaymentEventPublisher interface, not on how events are delivered.
     */
    public PaymentService(PaymentRepository payments, PaymentEventPublisher events) {
        this.payments = payments;
        this.events = events;
    }

    /**
     * Creates a PENDING payment and asks the ledger to move the money, or returns the payment already made with
     * this key. A repeated key with different details is refused, so a client bug cannot pass silently.
     */
    @Transactional
    public IdempotentResult<Payment> request(String idempotencyKey, NewPayment request) {
        if (request.payerId().equals(request.payeeId())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Payer and payee must be different");
        }
        boolean inserted = payments.insertIfAbsent(UUID.randomUUID(), idempotencyKey, request.payerId(),
                request.payeeId(), request.amount(), request.currency()) == 1;
        Payment payment = payments.findByPayerIdAndIdempotencyKey(request.payerId(), idempotencyKey)
                .orElseThrow(() -> new IllegalStateException("Payment vanished after insert"));

        if (!inserted) {
            if (!payment.matches(request.payeeId(), request.amount(), request.currency())) {
                throw new IdempotencyKeyReusedException();
            }
            return IdempotentResult.replayed(payment);
        }
        events.paymentRequested(payment);
        return IdempotentResult.created(payment);
    }

    /**
     * Returns a payment by id.
     * Throws a 404 error if there is none.
     */
    @Transactional(readOnly = true)
    public Payment get(UUID id) {
        return payments.findById(id).orElseThrow(() -> new PaymentNotFoundException(id));
    }

    /**
     * Records that the ledger moved the money, and announces it.
     * Called once per ledger event; the event handler skips redelivered events.
     */
    @Transactional
    public void recordCompleted(UUID paymentId) {
        Payment payment = requireForEvent(paymentId);
        payment.complete();
        events.paymentCompleted(payment);
    }

    /**
     * Records that the ledger refused the payment, and announces it.
     * Called once per ledger event; the event handler skips redelivered events.
     */
    @Transactional
    public void recordFailed(UUID paymentId, String reason) {
        Payment payment = requireForEvent(paymentId);
        payment.fail(reason);
        events.paymentFailed(payment);
    }

    /**
     * Loads the payment a ledger event is about.
     * A missing payment is a bug that retrying cannot fix, so it throws IllegalArgumentException (dead-letter topic).
     */
    private Payment requireForEvent(UUID paymentId) {
        return payments.findById(paymentId)
                .orElseThrow(() -> new IllegalArgumentException("Ledger event for unknown payment " + paymentId));
    }
}
