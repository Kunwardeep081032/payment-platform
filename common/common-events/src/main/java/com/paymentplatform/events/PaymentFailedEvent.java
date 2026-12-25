package com.paymentplatform.events;

import java.math.BigDecimal;
import java.util.UUID;

public record PaymentFailedEvent(
        UUID paymentId, UUID payerId, UUID payeeId, BigDecimal amount, String currency, String reason) {

    public static final String TYPE = "payment.failed";
}
