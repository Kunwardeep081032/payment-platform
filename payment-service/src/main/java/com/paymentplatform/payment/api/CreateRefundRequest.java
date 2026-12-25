package com.paymentplatform.payment.api;

import com.paymentplatform.payment.service.NewRefund;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CreateRefundRequest(
        @NotNull @Positive @Digits(integer = 15, fraction = 2) BigDecimal amount,
        @Size(max = 500) String reason) {

    /**
     * Trims the reason and treats a blank one as no reason.
     * So a retry that differs only in spaces still matches the original refund.
     */
    public CreateRefundRequest {
        reason = reason == null || reason.isBlank() ? null : reason.strip();
    }

    /**
     * Converts the HTTP body into the service's parameter object.
     * Keeps web types out of the service layer.
     */
    NewRefund toNewRefund() {
        return new NewRefund(amount, reason);
    }
}
