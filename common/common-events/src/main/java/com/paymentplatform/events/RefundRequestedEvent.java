package com.paymentplatform.events;

import java.math.BigDecimal;
import java.util.UUID;

public record RefundRequestedEvent(UUID refundId, UUID paymentId, BigDecimal amount) {

    public static final String TYPE = "refund.requested";
}
