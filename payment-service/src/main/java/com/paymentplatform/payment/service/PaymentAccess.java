package com.paymentplatform.payment.service;

import com.paymentplatform.common.web.CurrentUser;
import com.paymentplatform.payment.domain.Payment;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Who may do what with payments, in one place: pay only as yourself, see only payments you are part of, and
 * refund only payments you received. Each check answers 403 when it fails.
 */
@Component
public class PaymentAccess {

    private final CurrentUser currentUser;

    /**
     * Receives the current-user helper, which reads the user id from the access token.
     * In the "local" profile there is no token and every check passes.
     */
    public PaymentAccess(CurrentUser currentUser) {
        this.currentUser = currentUser;
    }

    /**
     * Allows a payment only from the logged-in user's own wallet.
     * Without this, anyone could put someone else's id in payerId and spend their money.
     */
    public void checkCanPayAs(UUID payerId) {
        currentUser.requireSelf(payerId);
    }

    /**
     * Allows viewing a payment, and its refunds, only to its payer and payee.
     * Everyone else gets 403.
     */
    public void checkCanView(Payment payment) {
        currentUser.requireAnyOf(payment.getPayerId(), payment.getPayeeId());
    }

    /**
     * Allows refunding only to the payee, since the money comes back out of their wallet.
     * The payer asks the payee for a refund; they cannot take the money back themselves.
     */
    public void checkCanRefund(Payment payment) {
        currentUser.requireSelf(payment.getPayeeId());
    }
}
