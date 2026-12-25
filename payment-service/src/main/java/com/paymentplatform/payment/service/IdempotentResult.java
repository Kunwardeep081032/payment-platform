package com.paymentplatform.payment.service;

/**
 * The outcome of a request that carries an idempotency key: the record, and whether this call created it.
 * The API answers 201 Created the first time and 200 OK, marked as a replay, when the key is repeated.
 */
public record IdempotentResult<T>(T value, boolean created) {

    /**
     * Wraps a record that this call created.
     * Static factory method, so call sites read as {@code IdempotentResult.created(payment)}.
     */
    public static <T> IdempotentResult<T> created(T value) {
        return new IdempotentResult<>(value, true);
    }

    /**
     * Wraps a record that an earlier call with the same key created.
     * Static factory method, so call sites read as {@code IdempotentResult.replayed(payment)}.
     */
    public static <T> IdempotentResult<T> replayed(T value) {
        return new IdempotentResult<>(value, false);
    }
}
