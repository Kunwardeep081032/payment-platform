package com.paymentplatform.payment.domain;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/** Repository pattern: the rest of the service reads and writes payments only through this interface. */
public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    /**
     * Inserts a PENDING payment unless this payer already used the idempotency key, and returns the rows inserted.
     * Two simultaneous requests with one key cannot both insert: the second waits for the first, then does nothing.
     */
    @Modifying
    @Query(value = """
            INSERT INTO payments (id, idempotency_key, payer_id, payee_id, amount, currency)
            VALUES (:id, :idempotencyKey, :payerId, :payeeId, :amount, :currency)
            ON CONFLICT (payer_id, idempotency_key) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(UUID id, String idempotencyKey, UUID payerId, UUID payeeId, BigDecimal amount,
                       String currency);

    /**
     * Finds the payment a payer created with an idempotency key.
     * Called right after {@link #insertIfAbsent}, whether or not that inserted a row.
     */
    Optional<Payment> findByPayerIdAndIdempotencyKey(UUID payerId, String idempotencyKey);

    /**
     * Loads a payment and locks its row until the transaction ends.
     * Refund requests hold this lock while they check and reserve the amount, so two cannot overspend it.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Payment p WHERE p.id = :id")
    Optional<Payment> findByIdForUpdate(UUID id);
}
