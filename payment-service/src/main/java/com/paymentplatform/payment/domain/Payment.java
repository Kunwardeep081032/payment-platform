package com.paymentplatform.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * A request to move money from payer to payee. The ledger moves the money; this records the outcome.
 * Rows are inserted by {@link PaymentRepository#insertIfAbsent}, so a retried request cannot create a second one.
 */
@Entity
@Table(name = "payments")
public class Payment {

    @Id
    private UUID id;

    @Column(nullable = false, updatable = false, length = 100)
    private String idempotencyKey;

    @Column(nullable = false, updatable = false)
    private UUID payerId;

    @Column(nullable = false, updatable = false)
    private UUID payeeId;

    @Column(nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false, updatable = false, length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProcessingStatus status;

    @Column(length = 500)
    private String failureReason;

    // Maintained by a database trigger when refunds are added or fail, so the application never writes it
    @Column(nullable = false, insertable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal refundedAmount;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    /**
     * Used only by Hibernate when loading a row.
     * New payments are inserted with a native query, never through this class.
     */
    protected Payment() {
    }

    /**
     * Records that the ledger moved the money.
     * Throws if the payment already has an outcome.
     */
    public void complete() {
        status = status.moveTo(ProcessingStatus.COMPLETED);
        updatedAt = now();
    }

    /**
     * Records that the ledger refused the payment, and why.
     * Throws if the payment already has an outcome.
     */
    public void fail(String reason) {
        status = status.moveTo(ProcessingStatus.FAILED);
        failureReason = reason;
        updatedAt = now();
    }

    /**
     * Tells whether a retried request asks for the same payment as the one saved under its key.
     * Amounts are compared by value, so 10 and 10.00 are the same.
     */
    public boolean matches(UUID payeeId, BigDecimal amount, String currency) {
        return this.payeeId.equals(payeeId) && this.amount.compareTo(amount) == 0 && this.currency.equals(currency);
    }

    /**
     * Returns how much can still be refunded: the amount less pending and completed refunds.
     * Read it with the payment row locked, or a concurrent refund could change it.
     */
    public BigDecimal refundableAmount() {
        return amount.subtract(refundedAmount);
    }

    /**
     * Returns the current time at the precision PostgreSQL stores.
     * Without the truncation a value read back from the database would differ from the one returned.
     */
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    /**
     * Returns the payment id.
     * The same id is the aggregate id of every event about this payment and its refunds.
     */
    public UUID getId() {
        return id;
    }

    /**
     * Returns the user who pays.
     * Holds a user-service id, which lives in another database, so it has no foreign key.
     */
    public UUID getPayerId() {
        return payerId;
    }

    /**
     * Returns the user who receives the money.
     * Holds a user-service id, which lives in another database, so it has no foreign key.
     */
    public UUID getPayeeId() {
        return payeeId;
    }

    /**
     * Returns the amount paid.
     * Always positive; refunds never change it.
     */
    public BigDecimal getAmount() {
        return amount;
    }

    /**
     * Returns the ISO 4217 currency code, such as INR.
     * Refunds of this payment are always in the same currency.
     */
    public String getCurrency() {
        return currency;
    }

    /**
     * Returns where the payment is in its lifecycle.
     * See {@link ProcessingStatus} for the allowed moves.
     */
    public ProcessingStatus getStatus() {
        return status;
    }

    /**
     * Returns why the ledger refused the payment.
     * Null unless the status is FAILED.
     */
    public String getFailureReason() {
        return failureReason;
    }

    /**
     * Returns the total of pending and completed refunds.
     * Pending refunds count, so the same money cannot be refunded twice while the ledger works.
     */
    public BigDecimal getRefundedAmount() {
        return refundedAmount;
    }

    /**
     * Returns when the payment was requested.
     * Set by the database on insert.
     */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * Returns when the status last changed.
     * Equal to the creation time until the ledger answers.
     */
    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
