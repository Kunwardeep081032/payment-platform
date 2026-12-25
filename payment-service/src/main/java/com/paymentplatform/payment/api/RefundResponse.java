package com.paymentplatform.payment.api;

import com.paymentplatform.payment.domain.ProcessingStatus;
import com.paymentplatform.payment.domain.Refund;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** What clients see of a refund. A separate type, so changing the entity cannot change the API by accident. */
public record RefundResponse(
        UUID id, UUID paymentId, BigDecimal amount, String reason, ProcessingStatus status, String failureReason,
        Instant createdAt, Instant updatedAt) {

    /**
     * Copies the fields clients may see from the entity.
     * The idempotency key is left out: it belongs to the client's request, not to the refund.
     */
    static RefundResponse from(Refund refund) {
        return new RefundResponse(refund.getId(), refund.getPaymentId(), refund.getAmount(), refund.getReason(),
                refund.getStatus(), refund.getFailureReason(), refund.getCreatedAt(), refund.getUpdatedAt());
    }
}
