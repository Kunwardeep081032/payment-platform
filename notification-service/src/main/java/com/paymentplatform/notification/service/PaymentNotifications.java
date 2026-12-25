package com.paymentplatform.notification.service;

import com.paymentplatform.events.PaymentCompletedEvent;
import com.paymentplatform.events.PaymentFailedEvent;
import com.paymentplatform.events.RefundCompletedEvent;
import com.paymentplatform.events.RefundFailedEvent;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Decides who hears about each payment event and what they are told. The only place message wording lives,
 * so changing a text never touches delivery code, and delivery never touches wording (single responsibility).
 */
@Component
public class PaymentNotifications {

    private final ContactService contacts;

    /**
     * Receives the contact service, used to put the other user's name in each message.
     * Addresses are not needed here; NotificationService looks those up per channel.
     */
    public PaymentNotifications(ContactService contacts) {
        this.contacts = contacts;
    }

    /**
     * Tells the payer the money left and the payee it arrived.
     * Each message names the other user.
     */
    public List<NotificationMessage> paymentCompleted(PaymentCompletedEvent event) {
        String amount = Amounts.format(event.amount(), event.currency());
        return List.of(
                new NotificationMessage(event.payerId(), "Payment sent",
                        "You paid " + amount + " to " + contacts.nameOf(event.payeeId()) + "."),
                new NotificationMessage(event.payeeId(), "Payment received",
                        "You received " + amount + " from " + contacts.nameOf(event.payerId()) + "."));
    }

    /**
     * Tells the payer the payment failed, and why.
     * The payee is not told: for them nothing happened.
     */
    public List<NotificationMessage> paymentFailed(PaymentFailedEvent event) {
        return List.of(new NotificationMessage(event.payerId(), "Payment failed",
                "Your payment of " + Amounts.format(event.amount(), event.currency()) + " to "
                        + contacts.nameOf(event.payeeId()) + " failed: " + event.reason() + "."));
    }

    /**
     * Tells the payer the money came back and the payee it was returned.
     * Each message names the other user.
     */
    public List<NotificationMessage> refundCompleted(RefundCompletedEvent event) {
        String amount = Amounts.format(event.amount(), event.currency());
        return List.of(
                new NotificationMessage(event.payerId(), "Refund received",
                        "You received a refund of " + amount + " from " + contacts.nameOf(event.payeeId()) + "."),
                new NotificationMessage(event.payeeId(), "Refund sent",
                        "You refunded " + amount + " to " + contacts.nameOf(event.payerId()) + "."));
    }

    /**
     * Tells the payee, who gives the money back, that the refund failed, and why.
     * Sends nothing for the ledger's copy of the event, which does not name the users.
     */
    public List<NotificationMessage> refundFailed(RefundFailedEvent event) {
        if (event.payeeId() == null) {
            return List.of();
        }
        return List.of(new NotificationMessage(event.payeeId(), "Refund failed",
                "Your refund of " + Amounts.format(event.amount(), event.currency()) + " to "
                        + contacts.nameOf(event.payerId()) + " failed: " + event.reason() + "."));
    }
}
