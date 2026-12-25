package com.paymentplatform.notification.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;

/** Formats money for people to read, such as "100.00 INR". */
final class Amounts {

    /**
     * Not meant to be instantiated.
     * This class only holds a static helper.
     */
    private Amounts() {
    }

    /**
     * Shows the amount with the currency's usual decimals, then its code: 100 INR becomes "100.00 INR".
     * Codes Java does not know are shown without trailing zeros instead of failing.
     */
    static String format(BigDecimal amount, String currency) {
        BigDecimal shown;
        try {
            int digits = Currency.getInstance(currency).getDefaultFractionDigits();
            shown = digits < 0 ? amount.stripTrailingZeros() : amount.setScale(digits, RoundingMode.HALF_UP);
        } catch (IllegalArgumentException unknownCurrency) {
            shown = amount.stripTrailingZeros();
        }
        return shown.toPlainString() + " " + currency;
    }
}
