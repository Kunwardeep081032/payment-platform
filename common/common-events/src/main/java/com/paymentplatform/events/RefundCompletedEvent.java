package com.paymentplatform.events;

import java.math.BigDecimal;
import java.util.UUID;

public record RefundCompletedEvent(
        UUID refundId, UUID paymentId, UUID payerId, UUID payeeId, BigDecimal amount, String currency) {

    public static final String TYPE = "refund.completed";
}
