package com.paymentplatform.notification;

import com.paymentplatform.common.messaging.EventMessage;
import com.paymentplatform.events.NotificationFailedEvent;
import com.paymentplatform.events.NotificationSentEvent;
import com.paymentplatform.events.PaymentFailedEvent;
import com.paymentplatform.events.UserRegisteredEvent;
import com.paymentplatform.notification.domain.NotificationRepository;
import com.paymentplatform.notification.messaging.EventDispatcher;
import com.paymentplatform.notification.service.NotificationEventPublisher;
import com.paymentplatform.notification.service.NotificationReconciler;
import com.paymentplatform.notification.service.ReconciliationSettings;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Delivery reports from the workers, and reconciliation of notifications that never got one.
 * Runs against the local database; each test is rolled back.
 */
@SpringBootTest
@ActiveProfiles("local")
@Transactional
class DeliveryTrackingTests {

    @Autowired
    EventDispatcher dispatcher;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    JsonMapper json;
    @Autowired
    EntityManager entityManager;
    @Autowired
    NotificationRepository notifications;
    @Autowired
    NotificationEventPublisher publisher;

    private final UUID user = UUID.randomUUID();
    private UUID notificationId;

    /**
     * Registers a user and creates one email notification for them, through a failed payment.
     * Every test starts from this single PENDING notification.
     */
    @BeforeEach
    void createNotification() {
        dispatch(UserRegisteredEvent.TYPE, new UserRegisteredEvent(user, "user-" + user + "@example.com", "Asha"));
        dispatch(PaymentFailedEvent.TYPE, new PaymentFailedEvent(
                UUID.randomUUID(), user, UUID.randomUUID(), new BigDecimal("5"), "INR", "Insufficient funds"));
        entityManager.flush();
        notificationId = jdbc.sql("SELECT id FROM notifications WHERE user_id = ?")
                .param(user).query(UUID.class).single();
    }

    /**
     * A sent report marks the notification SENT, with the tries and the delivery time.
     * A repeated confirmation, as after reconciliation, changes nothing.
     */
    @Test
    void sentReportMarksNotificationSent() {
        Instant sentAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
        dispatch(NotificationSentEvent.TYPE, new NotificationSentEvent(notificationId, 2, sentAt));
        dispatch(NotificationSentEvent.TYPE, new NotificationSentEvent(notificationId, 0, Instant.now()));

        Map<String, Object> row = row();
        assertThat(row.get("status")).isEqualTo("SENT");
        assertThat(row.get("attempts")).isEqualTo(2);
        assertThat(row.get("sent_at")).isNotNull();
    }

    /**
     * A failure report marks it FAILED with the error, but a later success still wins.
     * After that, a stray failure report cannot undo the delivery.
     */
    @Test
    void lateSuccessOverridesFailureButNotTheOtherWayRound() {
        dispatch(NotificationFailedEvent.TYPE, new NotificationFailedEvent(notificationId, 3, "Gave up: timeout"));
        assertThat(row()).containsEntry("status", "FAILED").containsEntry("last_error", "Gave up: timeout");

        dispatch(NotificationSentEvent.TYPE, new NotificationSentEvent(notificationId, 1, Instant.now()));
        dispatch(NotificationFailedEvent.TYPE, new NotificationFailedEvent(notificationId, 3, "Gave up again"));

        assertThat(row()).containsEntry("status", "SENT").containsEntry("attempts", 7);
    }

    /**
     * A report about a notification that does not exist is rejected as a bug.
     * IllegalArgumentException makes the Kafka error handler send it to the dead-letter topic.
     */
    @Test
    void rejectsReportForUnknownNotification() {
        EventMessage report = message(NotificationSentEvent.TYPE,
                new NotificationSentEvent(UUID.randomUUID(), 1, Instant.now()));

        assertThatThrownBy(() -> dispatcher.dispatch(report)).isInstanceOf(IllegalArgumentException.class);
    }

    /**
     * Without a report, the notification is left alone at first, then dispatched again, then given up on.
     * Each extra dispatch republishes the request for the email worker.
     */
    @Test
    void reconciliationAsksAgainThenGivesUp() {
        // A large batch, so leftover PENDING rows in the local database cannot crowd this one out
        NotificationReconciler reconciler = new NotificationReconciler(notifications, publisher,
                new ReconciliationSettings(false, Duration.ofMinutes(1), Duration.ofMinutes(15), 3, 100_000));

        reconcile(reconciler, Instant.now());
        assertThat(row()).containsEntry("status", "PENDING").containsEntry("dispatch_count", 1);

        reconcile(reconciler, Instant.now().plus(Duration.ofMinutes(16)));
        reconcile(reconciler, Instant.now().plus(Duration.ofMinutes(16)));
        assertThat(row()).containsEntry("status", "PENDING").containsEntry("dispatch_count", 3);
        assertThat(jdbc.sql("SELECT count(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = ?")
                .param(user).param("notification.email.requested").query(Long.class).single()).isEqualTo(3);

        reconcile(reconciler, Instant.now().plus(Duration.ofMinutes(16)));
        assertThat(row()).containsEntry("status", "FAILED")
                .containsEntry("last_error", "No delivery report after 3 dispatches");
    }

    /**
     * Runs one reconciliation as if the clock showed {@code now}.
     * Clears the persistence context first, as a separate scheduled run would start with an empty one.
     */
    private void reconcile(NotificationReconciler reconciler, Instant now) {
        entityManager.flush();
        entityManager.clear();
        reconciler.reconcile(now);
    }

    /**
     * Reads the test notification's tracking columns straight from the database.
     * Flushes first, so changes made through JPA are visible.
     */
    private Map<String, Object> row() {
        entityManager.flush();
        return jdbc.sql("SELECT status, attempts, last_error, sent_at, dispatch_count FROM notifications WHERE id = ?")
                .param(notificationId).query().singleRow();
    }

    /**
     * Builds an event with a new id and hands it to the dispatcher, as a Kafka listener would.
     * A new id each time, so repeated reports are not dropped as redeliveries.
     */
    private void dispatch(String type, Object payload) {
        dispatcher.dispatch(message(type, payload));
    }

    /**
     * Builds an event message with a new random id.
     * The payload is serialized the same way the outbox does it.
     */
    private EventMessage message(String type, Object payload) {
        return new EventMessage(UUID.randomUUID(), type, json.writeValueAsString(payload));
    }
}
