package com.paymentplatform.notification;

import com.paymentplatform.common.messaging.EventMessage;
import com.paymentplatform.events.PaymentCompletedEvent;
import com.paymentplatform.events.PaymentFailedEvent;
import com.paymentplatform.events.PaymentRequestedEvent;
import com.paymentplatform.events.RefundCompletedEvent;
import com.paymentplatform.events.RefundFailedEvent;
import com.paymentplatform.events.UserRegisteredEvent;
import com.paymentplatform.events.UserUpdatedEvent;
import com.paymentplatform.notification.messaging.EventDispatcher;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs against the local database. Each test is rolled back, so it leaves no data behind.
 * Incoming events are simulated by calling the dispatcher directly, so Kafka is not needed.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class NotificationTests {

    @Autowired
    EventDispatcher dispatcher;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    JsonMapper json;
    @Autowired
    MockMvc mvc;
    @Autowired
    EntityManager entityManager;

    private final UUID payer = UUID.randomUUID();
    private final UUID payee = UUID.randomUUID();
    private final String payerEmail = "payer-" + payer + "@example.com";
    private final String payeeEmail = "payee-" + payee + "@example.com";

    /**
     * Registers both users, as user-service would announce them.
     * Most tests need their contact details to address notifications.
     */
    @BeforeEach
    void registerUsers() {
        dispatch(UserRegisteredEvent.TYPE, new UserRegisteredEvent(payer, payerEmail, "Asha Rao"));
        dispatch(UserRegisteredEvent.TYPE, new UserRegisteredEvent(payee, payeeEmail, "Ravi Kumar"));
    }

    /**
     * user.updated replaces the stored name and email.
     * Later notifications then use the new details.
     */
    @Test
    void keepsContactDetailsUpToDate() {
        dispatch(UserUpdatedEvent.TYPE, new UserUpdatedEvent(payer, payerEmail, "Asha R. Mehta"));
        entityManager.flush();

        assertThat(jdbc.sql("SELECT full_name FROM user_contacts WHERE user_id = ?")
                .param(payer).query(String.class).single()).isEqualTo("Asha R. Mehta");
    }

    /**
     * A completed payment emails the payer and the payee, each naming the other user.
     * Each email is handed to the email worker through a notification.email.requested event.
     */
    @Test
    void completedPaymentEmailsBothUsers() {
        dispatch(PaymentCompletedEvent.TYPE,
                new PaymentCompletedEvent(UUID.randomUUID(), payer, payee, new BigDecimal("100"), "INR"));

        assertThat(bodies(payer)).containsExactly("EMAIL: You paid 100.00 INR to Ravi Kumar.");
        assertThat(bodies(payee)).containsExactly("EMAIL: You received 100.00 INR from Asha Rao.");

        JsonNode request = json.readTree(jdbc.sql(
                        "SELECT payload::text FROM outbox_events WHERE aggregate_id = ? AND event_type = ?")
                .param(payee).param("notification.email.requested").query(String.class).single());
        assertThat(request.get("recipient").asString()).isEqualTo(payeeEmail);
        assertThat(request.get("subject").asString()).isEqualTo("Payment received");
        assertThat(request.get("channel").asString()).isEqualTo("EMAIL");
    }

    /**
     * A failed payment tells only the payer, with the ledger's reason.
     * For the payee nothing happened, so they hear nothing.
     */
    @Test
    void failedPaymentTellsOnlyThePayer() {
        dispatch(PaymentFailedEvent.TYPE, new PaymentFailedEvent(
                UUID.randomUUID(), payer, payee, new BigDecimal("50.5"), "INR", "Insufficient funds"));

        assertThat(bodies(payer))
                .containsExactly("EMAIL: Your payment of 50.50 INR to Ravi Kumar failed: Insufficient funds.");
        assertThat(bodies(payee)).isEmpty();
    }

    /**
     * A completed refund tells both users; a failed one tells the payee, who gives the money back.
     * The ledger's copy of refund.failed names no users, so it notifies nobody.
     */
    @Test
    void refundOutcomesTellTheRightUsers() {
        UUID paymentId = UUID.randomUUID();
        dispatch(RefundCompletedEvent.TYPE, new RefundCompletedEvent(
                UUID.randomUUID(), paymentId, payer, payee, new BigDecimal("30"), "INR"));
        dispatch(RefundFailedEvent.TYPE, new RefundFailedEvent(UUID.randomUUID(), paymentId,
                new BigDecimal("20"), "Insufficient funds", payer, payee, "INR"));
        dispatch(RefundFailedEvent.TYPE,
                new RefundFailedEvent(UUID.randomUUID(), paymentId, new BigDecimal("20"), "Insufficient funds"));

        assertThat(bodies(payer)).containsExactly("EMAIL: You received a refund of 30.00 INR from Ravi Kumar.");
        assertThat(bodies(payee)).containsExactlyInAnyOrder(
                "EMAIL: You refunded 30.00 INR to Asha Rao.",
                "EMAIL: Your refund of 20.00 INR to Asha Rao failed: Insufficient funds.");
    }

    /**
     * Delivering the same event twice notifies once.
     * Kafka guarantees at-least-once delivery, so this happens in practice.
     */
    @Test
    void redeliveredEventNotifiesOnce() {
        EventMessage event = message(PaymentFailedEvent.TYPE, new PaymentFailedEvent(
                UUID.randomUUID(), payer, payee, new BigDecimal("5"), "INR", "Insufficient funds"));

        dispatcher.dispatch(event);
        dispatcher.dispatch(event);

        assertThat(bodies(payer)).hasSize(1);
    }

    /**
     * A user with no known contact details is skipped, and the other user is still notified.
     * Their message refers to the unknown user neutrally instead of failing.
     */
    @Test
    void skipsUnknownUserButNotifiesTheOther() {
        UUID stranger = UUID.randomUUID();
        dispatch(PaymentCompletedEvent.TYPE,
                new PaymentCompletedEvent(UUID.randomUUID(), payer, stranger, new BigDecimal("1"), "INR"));

        assertThat(bodies(payer)).containsExactly("EMAIL: You paid 1.00 INR to another user.");
        assertThat(bodies(stranger)).isEmpty();
    }

    /**
     * Request events, which share payment.events with outcomes, cause nothing.
     * They are not even recorded as processed, since no handler wants them.
     */
    @Test
    void ignoresEventsItHasNoHandlerFor() {
        EventMessage requested = message(PaymentRequestedEvent.TYPE,
                new PaymentRequestedEvent(UUID.randomUUID(), payer, payee, new BigDecimal("1"), "INR"));
        dispatcher.dispatch(requested);

        assertThat(bodies(payer)).isEmpty();
        assertThat(jdbc.sql("SELECT count(*) FROM processed_events WHERE event_id = ?")
                .param(requested.id()).query(Long.class).single()).isZero();
    }

    /**
     * The API lists a user's notifications and returns single ones.
     * Unknown ids get 404 and invalid parameters 400.
     */
    @Test
    void listsAndReturnsNotifications() throws Exception {
        dispatch(PaymentCompletedEvent.TYPE,
                new PaymentCompletedEvent(UUID.randomUUID(), payer, payee, new BigDecimal("10"), "INR"));
        dispatch(PaymentFailedEvent.TYPE, new PaymentFailedEvent(
                UUID.randomUUID(), payer, payee, new BigDecimal("99"), "INR", "Insufficient funds"));
        entityManager.flush();

        String list = mvc.perform(get("/api/notifications").param("userId", payer.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].channel").value("EMAIL"))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[0].recipient").value(payerEmail))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/api/notifications").param("userId", payer.toString()).param("limit", "1"))
                .andExpect(jsonPath("$.length()").value(1));

        String id = json.readTree(list).get(0).get("id").asString();
        mvc.perform(get("/api/notifications/{id}", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(payer.toString()));
        mvc.perform(get("/api/notifications/{id}", UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(get("/api/notifications")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/notifications").param("userId", payer.toString()).param("limit", "101"))
                .andExpect(status().isBadRequest());
    }

    /**
     * Builds an event with a new id and hands it to the dispatcher, as a Kafka listener would.
     * Use {@link #message} instead when the same event must be delivered twice.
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

    /**
     * Lists a user's notifications as "CHANNEL: body", straight from the database.
     * Flushes first, so notifications saved through JPA are visible to the query.
     */
    private List<String> bodies(UUID userId) {
        entityManager.flush();
        return jdbc.sql("SELECT channel || ': ' || body FROM notifications WHERE user_id = ? ORDER BY created_at")
                .param(userId).query(String.class).list();
    }
}
