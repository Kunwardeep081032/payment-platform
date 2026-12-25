package com.paymentplatform.payment.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Repository pattern: the rest of the service reads and writes refunds only through this interface. */
public interface RefundRepository extends JpaRepository<Refund, UUID> {

    /**
     * Finds the refund created for a payment with an idempotency key.
     * Lets a retried refund request return the original refund instead of making another.
     */
    Optional<Refund> findByPaymentIdAndIdempotencyKey(UUID paymentId, String idempotencyKey);

    /**
     * Lists every refund of a payment, oldest first.
     * A payment has few refunds, so the list is not paged.
     */
    List<Refund> findByPaymentIdOrderByCreatedAtAsc(UUID paymentId);
}
