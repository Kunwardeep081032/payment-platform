package com.paymentplatform.payment.service;

import java.math.BigDecimal;

/**
 * Parameter object for a refund request. The currency is always that of the payment.
 * Already validated by the API layer; the refund rules check it against the payment.
 */
public record NewRefund(BigDecimal amount, String reason) {
}
