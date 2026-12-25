package com.paymentplatform.ledger;

import com.paymentplatform.common.messaging.EventMessage;
import com.paymentplatform.events.PaymentRequestedEvent;
import com.paymentplatform.events.RefundRequestedEvent;
import com.paymentplatform.events.UserRegisteredEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs against the local database. Each test is rolled back, so it leaves no data behind. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
@Transactional
class LedgerTests {

    @Autowired
    LedgerEventHandler handler;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    JsonMapper json;
    @Autowired
    MockMvc mvc;

    private final UUID payer = UUID.randomUUID();
    private final UUID payee = UUID.randomUUID();

    @BeforeEach
    void openWalletsAndTopUpPayer() throws Exception {
        for (UUID user : List.of(payer, payee)) {
            send(UserRegisteredEvent.TYPE, new UserRegisteredEvent(user, user + "@example.com", "Test"));
        }
        topUp(UUID.randomUUID(), payer, "100").andExpect(status().isNoContent());
    }

    @Test
    void movesMoneyAndReportsCompletion() throws Exception {
        UUID paymentId = pay(payer, payee, "30.50");

        assertBalances("69.50", "30.50");
        assertThat(eventTypes(paymentId)).containsExactly("payment.completed");
        // Normally checked at commit, which never happens in a rolled back test
        jdbc.sql("SET CONSTRAINTS ALL IMMEDIATE").update();

        mvc.perform(get("/api/ledger/wallets/{id}/entries", payer).param("limit", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type").value("PAYMENT"))
                .andExpect(jsonPath("$[0].direction").value("DEBIT"))
                .andExpect(jsonPath("$[0].referenceId").value(paymentId.toString()));
    }

    @Test
    void rejectsPaymentThatCannotBeMade() {
        UUID tooMuch = pay(payer, payee, "100.01");
        UUID unknownPayee = pay(payer, UUID.randomUUID(), "1");

        assertBalances("100", "0");
        assertThat(eventTypes(tooMuch)).containsExactly("payment.failed");
        assertThat(eventTypes(unknownPayee)).containsExactly("payment.failed");
    }

    @Test
    void redeliveredEventHasNoFurtherEffect() {
        UUID paymentId = UUID.randomUUID();
        EventMessage event = message(PaymentRequestedEvent.TYPE,
                new PaymentRequestedEvent(paymentId, payer, payee, new BigDecimal("40"), "INR"));

        handler.handle(event);
        handler.handle(event);

        assertBalances("60", "40");
        assertThat(eventTypes(paymentId)).hasSize(1);
    }

    @Test
    void rejectedPaymentStaysRejectedAfterTopUp() throws Exception {
        UUID paymentId = UUID.randomUUID();
        EventMessage event = message(PaymentRequestedEvent.TYPE,
                new PaymentRequestedEvent(paymentId, payer, payee, new BigDecimal("150"), "INR"));

        handler.handle(event);
        topUp(UUID.randomUUID(), payer, "100").andExpect(status().isNoContent());
        handler.handle(event);

        assertBalances("200", "0");
        assertThat(eventTypes(paymentId)).containsExactly("payment.failed");
    }

    @Test
    void refundsUnlessPayeeHasSpentTheMoney() {
        UUID paymentId = pay(payer, payee, "50");

        refund(paymentId, "20");
        assertBalances("70", "30");

        refund(paymentId, "30.01");
        assertBalances("70", "30");
        assertThat(eventTypes(paymentId)).containsExactly("payment.completed", "refund.completed", "refund.failed");
    }

    @Test
    void repeatedTopUpIsAppliedOnce() throws Exception {
        UUID requestId = UUID.randomUUID();

        topUp(requestId, payee, "25").andExpect(status().isNoContent());
        topUp(requestId, payee, "25").andExpect(status().isNoContent());
        topUp(requestId, payee, "26").andExpect(status().isConflict());

        assertBalances("100", "25");
    }

    @Test
    void validatesRequests() throws Exception {
        topUp(UUID.randomUUID(), payer, "-5").andExpect(status().isBadRequest());
        topUp(UUID.randomUUID(), payer, "1.001").andExpect(status().isBadRequest());
        topUp(UUID.randomUUID(), UUID.randomUUID(), "5").andExpect(status().isNotFound());
        mvc.perform(get("/api/ledger/wallets/{id}", UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(get("/api/ledger/wallets/{id}/entries", payer).param("limit", "101"))
                .andExpect(status().isBadRequest());
    }

    private UUID pay(UUID from, UUID to, String amount) {
        UUID paymentId = UUID.randomUUID();
        send(PaymentRequestedEvent.TYPE,
                new PaymentRequestedEvent(paymentId, from, to, new BigDecimal(amount), "INR"));
        return paymentId;
    }

    private void refund(UUID paymentId, String amount) {
        send(RefundRequestedEvent.TYPE,
                new RefundRequestedEvent(UUID.randomUUID(), paymentId, new BigDecimal(amount)));
    }

    private ResultActions topUp(UUID requestId, UUID userId, String amount) throws Exception {
        return mvc.perform(post("/api/ledger/top-ups").contentType(MediaType.APPLICATION_JSON).content(
                "{\"requestId\":\"%s\",\"userId\":\"%s\",\"amount\":%s}".formatted(requestId, userId, amount)));
    }

    private void send(String type, Object payload) {
        handler.handle(message(type, payload));
    }

    private EventMessage message(String type, Object payload) {
        return new EventMessage(UUID.randomUUID(), type, json.writeValueAsString(payload));
    }

    private void assertBalances(String payerBalance, String payeeBalance) {
        assertThat(balance(payer)).isEqualByComparingTo(payerBalance);
        assertThat(balance(payee)).isEqualByComparingTo(payeeBalance);
    }

    private BigDecimal balance(UUID userId) {
        return jdbc.sql("SELECT balance FROM accounts WHERE owner_id = ?").param(userId)
                .query(BigDecimal.class).single();
    }

    private List<String> eventTypes(UUID aggregateId) {
        return jdbc.sql("SELECT event_type FROM outbox_events WHERE aggregate_id = ? ORDER BY created_at")
                .param(aggregateId).query(String.class).list();
    }
}
