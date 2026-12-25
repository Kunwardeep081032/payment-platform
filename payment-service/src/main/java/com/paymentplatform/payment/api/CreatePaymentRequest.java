package com.paymentplatform.payment.api;

import com.paymentplatform.payment.service.NewPayment;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.UUID;

// payerId must be the logged-in user; PaymentAccess refuses anything else with 403
public record CreatePaymentRequest(
        @NotNull UUID payerId,
        @NotNull UUID payeeId,
        @NotNull @Positive @Digits(integer = 15, fraction = 2) BigDecimal amount,
        @NotNull @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter ISO 4217 code") String currency) {

    /**
     * Normalizes the currency, so "inr " is accepted as INR.
     * Runs before validation, so the pattern check sees the normalized value.
     */
    public CreatePaymentRequest {
        currency = currency == null ? null : currency.strip().toUpperCase(Locale.ROOT);
    }

    /**
     * Converts the HTTP body into the service's parameter object.
     * Keeps web types out of the service layer.
     */
    NewPayment toNewPayment() {
        return new NewPayment(payerId, payeeId, amount, currency);
    }
}
