package com.paymentplatform.payment;

import com.paymentplatform.common.messaging.EventMessage;
import com.paymentplatform.events.PaymentCompletedEvent;
import com.paymentplatform.events.PaymentFailedEvent;
import com.paymentplatform.events.RefundCompletedEvent;
import com.paymentplatform.events.RefundFailedEvent;
import com.paymentplatform.payment.domain.InvalidStatusTransitionException;
import com.paymentplatform.payment.messaging.LedgerEventDispatcher;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Runs against the local database. Each test is rolled back, so it leaves no data behind.
 * Ledger answers are simulated by calling the dispatcher directly, so Kafka is not needed.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class PaymentTests {

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    LedgerEventDispatcher dispatcher;
    @Autowired
    EntityManager entityManager;

    private final UUID payer = UUID.randomUUID();
    private final UUID payee = UUID.randomUUID();

    /**
     * A new payment starts PENDING and saves payment.requested for the ledger.
     * The response has a Location header pointing at the new payment.
     */
    @Test
    void createsPendingPaymentAndAsksLedger() throws Exception {
        UUID id = idOf(pay(newKey(), "100.50")
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.currency").value("INR")));

        assertThat(eventTypes(id)).containsExactly("payment.requested");
        JsonNode event = json.readTree(jdbc.sql("SELECT payload::text FROM outbox_events WHERE aggregate_id = ?")
                .param(id).query(String.class).single());
        assertThat(event.get("payerId").asString()).isEqualTo(payer.toString());
        assertThat(event.get("amount").decimalValue()).isEqualByComparingTo("100.50");
    }

    /**
     * Repeating a key returns the first payment and saves no second event.
     * Reusing the key for a different amount is refused.
     */
    @Test
    void repeatedKeyReturnsSamePayment() throws Exception {
        String key = newKey();
        UUID id = idOf(pay(key, "10").andExpect(status().isCreated()));

        pay(key, "10.00")
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(id.toString()));
        pay(key, "11").andExpect(status().isConflict());

        assertThat(eventTypes(id)).containsExactly("payment.requested");
    }

    /**
     * Bad input gets a 400 response and creates nothing.
     * Covers the header, field validation and the payer-is-payee rule.
     */
    @Test
    void validatesRequests() throws Exception {
        send(post("/api/payments"), paymentBody(payer, payee, "1", "INR")).andExpect(status().isBadRequest());
        send(post("/api/payments").header("Idempotency-Key", "k".repeat(101)), paymentBody(payer, payee, "1", "INR"))
                .andExpect(status().isBadRequest());
        send(withKey(newKey()), paymentBody(payer, payee, "-1", "INR"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").exists());
        send(withKey(newKey()), paymentBody(payer, payee, "1.001", "INR")).andExpect(status().isBadRequest());
        send(withKey(newKey()), paymentBody(payer, payee, "1", "rupees"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.currency").exists());
        send(withKey(newKey()), paymentBody(payer, payer, "1", "INR"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Payer and payee must be different"));

        assertThat(jdbc.sql("SELECT count(*) FROM payments WHERE payer_id = ?").param(payer).query(Long.class).single())
                .isZero();
    }

    /**
     * The ledger's answer completes the payment and is announced on payment.events.
     * A redelivered ledger event changes nothing and announces nothing more.
     */
    @Test
    void completesPaymentOnceEvenIfEventIsRedelivered() throws Exception {
        UUID id = createPayment("100");
        EventMessage completed = ledgerEvent(PaymentCompletedEvent.TYPE,
                new PaymentCompletedEvent(id, payer, payee, new BigDecimal("100"), "INR"));

        dispatch(completed);
        dispatch(completed);

        send(get("/api/payments/{id}", id)).andExpect(jsonPath("$.status").value("COMPLETED"));
        assertThat(eventTypes(id)).containsExactly("payment.requested", "payment.completed");
    }

    /**
     * A refused payment keeps the ledger's reason and cannot be refunded.
     * A later contradictory answer is rejected, so it would go to the dead-letter topic.
     */
    @Test
    void failedPaymentKeepsReasonAndCannotBeRefunded() throws Exception {
        UUID id = createPayment("100");
        dispatch(ledgerEvent(PaymentFailedEvent.TYPE,
                new PaymentFailedEvent(id, payer, payee, new BigDecimal("100"), "INR", "Insufficient funds")));

        send(get("/api/payments/{id}", id))
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.failureReason").value("Insufficient funds"));
        refund(id, newKey(), "10")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Only completed payments can be refunded"));
        assertThat(eventTypes(id)).containsExactly("payment.requested", "payment.failed");

        EventMessage contradiction = ledgerEvent(PaymentCompletedEvent.TYPE,
                new PaymentCompletedEvent(id, payer, payee, new BigDecimal("100"), "INR"));
        assertThatThrownBy(() -> dispatch(contradiction)).isInstanceOf(InvalidStatusTransitionException.class);
    }

    /**
     * Refunds may not add up to more than the payment, counting pending ones.
     * A failed refund frees its amount, and a completed one is announced.
     */
    @Test
    void refundsUpToThePaymentAmount() throws Exception {
        UUID paymentId = completedPayment("100");

        String firstKey = newKey();
        UUID first = idOf(refund(paymentId, firstKey, "30")
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("PENDING")));
        refund(paymentId, firstKey, "30").andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(first.toString()));
        refund(paymentId, newKey(), "70.01")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Refund exceeds the amount left to refund: 70 INR"));
        assertThat(refundedAmount(paymentId)).isEqualByComparingTo("30");

        dispatch(ledgerEvent(RefundFailedEvent.TYPE,
                new RefundFailedEvent(first, paymentId, new BigDecimal("30"), "Insufficient funds")));
        assertThat(refundedAmount(paymentId)).isEqualByComparingTo("0");
        JsonNode refundFailed = json.readTree(jdbc.sql(
                        "SELECT payload::text FROM outbox_events WHERE event_type = 'refund.failed' AND aggregate_id = ?")
                .param(paymentId).query(String.class).single());
        assertThat(refundFailed.get("payeeId").asString()).isEqualTo(payee.toString());
        assertThat(refundFailed.get("currency").asString()).isEqualTo("INR");

        UUID second = idOf(refund(paymentId, newKey(), "100").andExpect(status().isCreated()));
        dispatch(ledgerEvent(RefundCompletedEvent.TYPE,
                new RefundCompletedEvent(second, paymentId, payer, payee, new BigDecimal("100"), "INR")));

        send(get("/api/payments/{id}/refunds", paymentId))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("FAILED"))
                .andExpect(jsonPath("$[0].failureReason").value("Insufficient funds"))
                .andExpect(jsonPath("$[1].status").value("COMPLETED"));
        send(get("/api/payments/{id}/refunds/{refundId}", paymentId, second))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        assertThat(refundedAmount(paymentId)).isEqualByComparingTo("100");
        assertThat(eventTypes(paymentId)).containsExactly("payment.requested", "payment.completed",
                "refund.requested", "refund.failed", "refund.requested", "refund.completed");
    }

    /**
     * Unknown ids get a 404 response and malformed ids a 400 response.
     * A refund looked up under the wrong payment is also not found.
     */
    @Test
    void reportsUnknownAndMalformedIds() throws Exception {
        UUID unknown = UUID.randomUUID();
        send(get("/api/payments/{id}", unknown)).andExpect(status().isNotFound());
        send(get("/api/payments/{id}/refunds", unknown)).andExpect(status().isNotFound());
        refund(unknown, newKey(), "1").andExpect(status().isNotFound());
        send(get("/api/payments/123")).andExpect(status().isBadRequest());

        UUID paymentId = completedPayment("10");
        UUID refundId = idOf(refund(paymentId, newKey(), "1").andExpect(status().isCreated()));
        send(get("/api/payments/{id}/refunds/{refundId}", createPayment("5"), refundId))
                .andExpect(status().isNotFound());
    }

    /**
     * Creates a payment through the API and returns its id.
     * Shared setup for tests that are about what happens after creation.
     */
    private UUID createPayment(String amount) throws Exception {
        return idOf(pay(newKey(), amount).andExpect(status().isCreated()));
    }

    /**
     * Creates a payment and simulates the ledger completing it.
     * Refund tests need a completed payment to start from.
     */
    private UUID completedPayment(String amount) throws Exception {
        UUID id = createPayment(amount);
        dispatch(ledgerEvent(PaymentCompletedEvent.TYPE,
                new PaymentCompletedEvent(id, payer, payee, new BigDecimal(amount), "INR")));
        return id;
    }

    /**
     * Sends a payment request from {@code payer} to {@code payee} in INR.
     * Returns the result so the caller can check the response.
     */
    private ResultActions pay(String key, String amount) throws Exception {
        return send(withKey(key), paymentBody(payer, payee, amount, "INR"));
    }

    /**
     * Sends a refund request for a payment.
     * Returns the result so the caller can check the response.
     */
    private ResultActions refund(UUID paymentId, String key, String amount) throws Exception {
        return send(post("/api/payments/{id}/refunds", paymentId).header("Idempotency-Key", key),
                json.writeValueAsString(Map.of("amount", new BigDecimal(amount), "reason", "Test")));
    }

    /**
     * Builds a payment creation request with an Idempotency-Key header.
     * The body is added by {@link #send(MockHttpServletRequestBuilder, String)}.
     */
    private MockHttpServletRequestBuilder withKey(String key) {
        return post("/api/payments").header("Idempotency-Key", key);
    }

    /**
     * Builds a payment request body as JSON.
     * Uses a HashMap so tests can leave fields out or make them invalid.
     */
    private String paymentBody(UUID from, UUID to, String amount, String currency) {
        Map<String, Object> body = new HashMap<>();
        body.put("payerId", from);
        body.put("payeeId", to);
        body.put("amount", new BigDecimal(amount));
        body.put("currency", currency);
        return json.writeValueAsString(body);
    }

    /**
     * Sends a request with a JSON body.
     * See {@link #send(MockHttpServletRequestBuilder)} for why the persistence context is cleared first.
     */
    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return send(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    /**
     * Sends a request as a fresh request would see the data.
     * The whole test shares one transaction, so flush and clear first, or entities cached earlier would be reused.
     */
    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        freshPersistenceContext();
        return mvc.perform(request);
    }

    /**
     * Hands a ledger event to the dispatcher, as the Kafka listener would.
     * Clears the persistence context first, like {@link #send(MockHttpServletRequestBuilder)}.
     */
    private void dispatch(EventMessage event) {
        freshPersistenceContext();
        dispatcher.dispatch(event);
    }

    /**
     * Builds a ledger event with a new event id.
     * Keep the returned message to deliver the exact same event twice.
     */
    private EventMessage ledgerEvent(String type, Object payload) {
        return new EventMessage(UUID.randomUUID(), type, json.writeValueAsString(payload));
    }

    /**
     * Writes pending changes to the database and forgets every loaded entity.
     * Makes database triggers' effects, such as refunded_amount, visible to the next read.
     */
    private void freshPersistenceContext() {
        entityManager.flush();
        entityManager.clear();
    }

    /**
     * Reads the id field from a JSON response.
     * Works for both payment and refund responses.
     */
    private UUID idOf(ResultActions result) throws Exception {
        return UUID.fromString(json.readTree(result.andReturn().getResponse().getContentAsString())
                .get("id").asString());
    }

    /**
     * Reads the refunded total straight from the database.
     * The trigger maintains it, so this checks the trigger and the application together.
     */
    private BigDecimal refundedAmount(UUID paymentId) {
        freshPersistenceContext();
        return jdbc.sql("SELECT refunded_amount FROM payments WHERE id = ?")
                .param(paymentId).query(BigDecimal.class).single();
    }

    /**
     * Lists the types of events saved in the outbox for a payment, oldest first.
     * Refund events use the payment id as aggregate id, so they appear here too.
     */
    private List<String> eventTypes(UUID paymentId) {
        return jdbc.sql("SELECT event_type FROM outbox_events WHERE aggregate_id = ? ORDER BY created_at")
                .param(paymentId).query(String.class).list();
    }

    /**
     * Returns a new random idempotency key.
     * Each request that should create something gets its own.
     */
    private static String newKey() {
        return UUID.randomUUID().toString();
    }
}
