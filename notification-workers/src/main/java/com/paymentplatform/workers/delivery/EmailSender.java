package com.paymentplatform.workers.delivery;

import com.paymentplatform.events.NotificationRequestedEvent;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

/** Sends email over SMTP; MailHog locally. Knows nothing about retries or duplicates: the decorators handle those. */
public class EmailSender implements NotificationSender {

    private final JavaMailSender mail;
    private final String from;

    /**
     * Receives Spring's mail sender, configured by spring.mail.*, and the From address.
     * Built by SenderConfig, which wraps it in the decorators.
     */
    public EmailSender(JavaMailSender mail, String from) {
        this.mail = mail;
        this.from = from;
    }

    /**
     * Sends the notification as a plain-text email.
     * A malformed message is a permanent failure; anything else, such as the server being down, is retryable.
     */
    @Override
    public DeliveryReceipt send(NotificationRequestedEvent request) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(request.recipient());
        message.setSubject(request.subject());
        message.setText(request.body());
        try {
            mail.send(message);
            return DeliveryReceipt.sent();
        } catch (MailParseException | MailPreparationException e) {
            throw DeliveryException.permanent("Invalid email: " + e.getMessage(), e);
        } catch (MailAuthenticationException e) {
            throw DeliveryException.retryable("Mail server rejected our login", e);
        } catch (MailException e) {
            throw DeliveryException.retryable("Mail server unavailable: " + e.getMessage(), e);
        }
    }
}
