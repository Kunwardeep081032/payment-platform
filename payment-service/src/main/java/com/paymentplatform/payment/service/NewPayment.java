package com.paymentplatform.payment.service;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Parameter object for a payment request, so the service does not take a long list of arguments.
 * Already validated by the API layer; the service checks the rules that need more than one field.
 */
public record NewPayment(UUID payerId, UUID payeeId, BigDecimal amount, String currency) {
}
