package com.paymentplatform.payment.api;

import com.paymentplatform.payment.domain.Payment;
import com.paymentplatform.payment.domain.ProcessingStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** What clients see of a payment. A separate type, so changing the entity cannot change the API by accident. */
public record PaymentResponse(
        UUID id, UUID payerId, UUID payeeId, BigDecimal amount, String currency, ProcessingStatus status,
        String failureReason, BigDecimal refundedAmount, Instant createdAt, Instant updatedAt) {

    /**
     * Copies the fields clients may see from the entity.
     * The idempotency key is left out: it belongs to the client's request, not to the payment.
     */
    static PaymentResponse from(Payment payment) {
        return new PaymentResponse(payment.getId(), payment.getPayerId(), payment.getPayeeId(), payment.getAmount(),
                payment.getCurrency(), payment.getStatus(), payment.getFailureReason(), payment.getRefundedAmount(),
                payment.getCreatedAt(), payment.getUpdatedAt());
    }
}
