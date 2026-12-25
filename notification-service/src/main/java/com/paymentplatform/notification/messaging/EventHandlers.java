package com.paymentplatform.notification.messaging;

import com.paymentplatform.events.NotificationFailedEvent;
import com.paymentplatform.events.NotificationSentEvent;
import com.paymentplatform.events.PaymentCompletedEvent;
import com.paymentplatform.events.PaymentFailedEvent;
import com.paymentplatform.events.RefundCompletedEvent;
import com.paymentplatform.events.RefundFailedEvent;
import com.paymentplatform.events.UserRegisteredEvent;
import com.paymentplatform.events.UserUpdatedEvent;
import com.paymentplatform.notification.service.ContactService;
import com.paymentplatform.notification.service.NotificationService;
import com.paymentplatform.notification.service.PaymentNotifications;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

/**
 * The complete list of events this service reacts to, and what it does for each. Each @Bean method is a small
 * factory; adding an event means adding one method here and nothing in the dispatcher (open/closed).
 */
@Configuration
class EventHandlers {

    /**
     * Saves a new user's contact details.
     * Needed before that user can be notified of anything.
     */
    @Bean
    EventHandler userRegistered(JsonMapper json, ContactService contacts) {
        return new JsonEventHandler<>(json, UserRegisteredEvent.TYPE, UserRegisteredEvent.class,
                (eventId, event) -> contacts.save(event.userId(), event.email(), event.fullName()));
    }

    /**
     * Updates a user's contact details after they change in user-service.
     * Later notifications use the new details; earlier ones keep the address they were sent to.
     */
    @Bean
    EventHandler userUpdated(JsonMapper json, ContactService contacts) {
        return new JsonEventHandler<>(json, UserUpdatedEvent.TYPE, UserUpdatedEvent.class,
                (eventId, event) -> contacts.save(event.userId(), event.email(), event.fullName()));
    }

    /**
     * Notifies payer and payee that a payment went through.
     * The wording comes from PaymentNotifications; delivery from NotificationService.
     */
    @Bean
    EventHandler paymentCompleted(JsonMapper json, PaymentNotifications wording, NotificationService notifications) {
        return new JsonEventHandler<>(json, PaymentCompletedEvent.TYPE, PaymentCompletedEvent.class,
                (eventId, event) -> notifications.send(eventId, wording.paymentCompleted(event)));
    }

    /**
     * Notifies the payer that a payment failed.
     * The wording comes from PaymentNotifications; delivery from NotificationService.
     */
    @Bean
    EventHandler paymentFailed(JsonMapper json, PaymentNotifications wording, NotificationService notifications) {
        return new JsonEventHandler<>(json, PaymentFailedEvent.TYPE, PaymentFailedEvent.class,
                (eventId, event) -> notifications.send(eventId, wording.paymentFailed(event)));
    }

    /**
     * Notifies payer and payee that a refund went through.
     * The wording comes from PaymentNotifications; delivery from NotificationService.
     */
    @Bean
    EventHandler refundCompleted(JsonMapper json, PaymentNotifications wording, NotificationService notifications) {
        return new JsonEventHandler<>(json, RefundCompletedEvent.TYPE, RefundCompletedEvent.class,
                (eventId, event) -> notifications.send(eventId, wording.refundCompleted(event)));
    }

    /**
     * Notifies the payee that a refund failed.
     * The wording comes from PaymentNotifications; delivery from NotificationService.
     */
    @Bean
    EventHandler refundFailed(JsonMapper json, PaymentNotifications wording, NotificationService notifications) {
        return new JsonEventHandler<>(json, RefundFailedEvent.TYPE, RefundFailedEvent.class,
                (eventId, event) -> notifications.send(eventId, wording.refundFailed(event)));
    }

    /**
     * Applies a worker's report that a notification was delivered.
     * Also confirms deliveries again after reconciliation, which changes nothing the second time.
     */
    @Bean
    EventHandler notificationSent(JsonMapper json, NotificationService notifications) {
        return new JsonEventHandler<>(json, NotificationSentEvent.TYPE, NotificationSentEvent.class,
                (eventId, event) -> notifications.recordSent(event.notificationId(), event.attempts(),
                        event.sentAt()));
    }

    /**
     * Applies a worker's report that it gave up on a notification.
     * The notification becomes FAILED with the worker's error.
     */
    @Bean
    EventHandler notificationFailed(JsonMapper json, NotificationService notifications) {
        return new JsonEventHandler<>(json, NotificationFailedEvent.TYPE, NotificationFailedEvent.class,
                (eventId, event) -> notifications.recordFailed(event.notificationId(), event.attempts(),
                        event.error()));
    }
}
