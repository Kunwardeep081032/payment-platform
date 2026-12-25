package com.paymentplatform.payment.domain;

/**
 * Lifecycle shared by payments and refunds: PENDING until the ledger answers, then COMPLETED or FAILED.
 * A small state machine: the allowed moves live here, so no other code can put a record in an invalid state.
 */
public enum ProcessingStatus {
    PENDING,
    COMPLETED,
    FAILED;

    /**
     * Tells whether a record in this status may move to {@code next}.
     * Only PENDING can move, and only to a final status, so a final outcome is never overwritten.
     */
    public boolean canMoveTo(ProcessingStatus next) {
        return this == PENDING && next != PENDING;
    }

    /**
     * Returns {@code next} if the move is allowed, otherwise throws.
     * Entities call this for every status change, which keeps the rule in one place.
     */
    public ProcessingStatus moveTo(ProcessingStatus next) {
        if (!canMoveTo(next)) {
            throw new InvalidStatusTransitionException(this, next);
        }
        return next;
    }
}
