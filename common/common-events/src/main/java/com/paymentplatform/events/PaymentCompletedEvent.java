package com.paymentplatform.events;

import java.math.BigDecimal;
import java.util.UUID;

public record PaymentCompletedEvent(UUID paymentId, UUID payerId, UUID payeeId, BigDecimal amount, String currency) {

    public static final String TYPE = "payment.completed";
}
