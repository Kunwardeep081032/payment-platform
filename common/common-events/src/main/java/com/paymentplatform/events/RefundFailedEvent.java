package com.paymentplatform.events;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * A refund the ledger could not make. payment-service fills in the payer, payee and currency when it re-publishes
 * the event on payment.events, so notification-service can address it; the ledger's own copy leaves them null.
 */
public record RefundFailedEvent(UUID refundId, UUID paymentId, BigDecimal amount, String reason,
                                UUID payerId, UUID payeeId, String currency) {

    public static final String TYPE = "refund.failed";

    /**
     * Builds the event without the parties and currency, as the ledger does.
     * The ledger's consumer, payment-service, only needs the refund id and the reason.
     */
    public RefundFailedEvent(UUID refundId, UUID paymentId, BigDecimal amount, String reason) {
        this(refundId, paymentId, amount, reason, null, null, null);
    }
}
