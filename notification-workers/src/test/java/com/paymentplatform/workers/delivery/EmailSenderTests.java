package com.paymentplatform.workers.delivery;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class EmailSenderTests {

    private final JavaMailSender mail = mock(JavaMailSender.class);
    private final EmailSender sender = new EmailSender(mail, "no-reply@paymentplatform.local");

    /**
     * The email carries the recipient, subject and text from the request.
     * The From address comes from configuration.
     */
    @Test
    void sendsThePlainTextEmail() {
        assertThat(sender.send(TestRequests.request("EMAIL"))).isEqualTo(DeliveryReceipt.sent());

        ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(sent.capture());
        assertThat(sent.getValue().getTo()).containsExactly("asha@example.com");
        assertThat(sent.getValue().getFrom()).isEqualTo("no-reply@paymentplatform.local");
        assertThat(sent.getValue().getSubject()).isEqualTo("Payment received");
        assertThat(sent.getValue().getText()).isEqualTo("You received 100.00 INR from Ravi Kumar.");
    }

    /**
     * A mail server that cannot be reached is a retryable failure.
     * It may well be back on the next try.
     */
    @Test
    void treatsServerProblemsAsRetryable() {
        doThrow(new MailSendException("Connection refused")).when(mail).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> sender.send(TestRequests.request("EMAIL")))
                .isInstanceOfSatisfying(DeliveryException.class, e -> assertThat(e.isRetryable()).isTrue());
    }

    /**
     * A message that cannot be built, such as one with a malformed address, is a permanent failure.
     * Retrying would fail the same way every time.
     */
    @Test
    void treatsMalformedMessagesAsPermanent() {
        doThrow(new MailParseException("Illegal address")).when(mail).send(any(SimpleMailMessage.class));

        assertThatThrownBy(() -> sender.send(TestRequests.request("EMAIL")))
                .isInstanceOfSatisfying(DeliveryException.class, e -> assertThat(e.isRetryable()).isFalse());
    }
}
