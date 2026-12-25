package com.paymentplatform.payment;

import com.paymentplatform.common.messaging.EventMessage;
import com.paymentplatform.events.PaymentCompletedEvent;
import com.paymentplatform.payment.messaging.LedgerEventDispatcher;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Who may do what with payments, with security on as in production. Requests carry a mock token whose subject
 * is the calling user. Runs against the local database; each test is rolled back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PaymentAccessTests {

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    LedgerEventDispatcher dispatcher;
    @Autowired
    EntityManager entityManager;

    private final UUID payer = UUID.randomUUID();
    private final UUID payee = UUID.randomUUID();
    private final UUID stranger = UUID.randomUUID();

    /**
     * Users may only pay from their own wallet.
     * Putting someone else's id in payerId is refused with 403.
     */
    @Test
    void paysOnlyAsYourself() throws Exception {
        pay(stranger).andExpect(status().isForbidden());
        pay(payer).andExpect(status().isCreated());
    }

    /**
     * Only the payer and payee may see a payment and its refunds.
     * Anyone else gets 403.
     */
    @Test
    void showsPaymentOnlyToItsParties() throws Exception {
        UUID paymentId = createdPayment();

        send(get("/api/payments/{id}", paymentId), payer).andExpect(status().isOk());
        send(get("/api/payments/{id}", paymentId), payee).andExpect(status().isOk());
        send(get("/api/payments/{id}", paymentId), stranger).andExpect(status().isForbidden());
        send(get("/api/payments/{id}/refunds", paymentId), stranger).andExpect(status().isForbidden());
    }

    /**
     * Only the payee may refund, since the money comes out of their wallet.
     * The payer and strangers get 403.
     */
    @Test
    void refundsOnlyByThePayee() throws Exception {
        UUID paymentId = createdPayment();
        dispatch(new PaymentCompletedEvent(paymentId, payer, payee, new BigDecimal("50"), "INR"));

        refund(paymentId, payer).andExpect(status().isForbidden());
        refund(paymentId, stranger).andExpect(status().isForbidden());
        refund(paymentId, payee).andExpect(status().isCreated());
    }

    /**
     * Creates a 50 INR payment from payer to payee and returns its id.
     * Shared setup for the viewing and refund tests.
     */
    private UUID createdPayment() throws Exception {
        String body = pay(payer).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(json.readTree(body).get("id").asString());
    }

    /**
     * Sends a payment from {@code payer} to {@code payee}, made by the given user.
     * The body always names payer as the payer; only the caller changes.
     */
    private ResultActions pay(UUID asUser) throws Exception {
        return send(post("/api/payments").header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("payerId", payer, "payeeId", payee,
                        "amount", new BigDecimal("50"), "currency", "INR"))), asUser);
    }

    /**
     * Requests a 10 INR refund of a payment, made by the given user.
     * Returns the result so the caller can check the status.
     */
    private ResultActions refund(UUID paymentId, UUID asUser) throws Exception {
        return send(post("/api/payments/{id}/refunds", paymentId)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("amount", new BigDecimal("10")))), asUser);
    }

    /**
     * Simulates the ledger completing a payment.
     * Clears the persistence context first, as a separate Kafka delivery would start with an empty one.
     */
    private void dispatch(PaymentCompletedEvent event) {
        entityManager.flush();
        entityManager.clear();
        dispatcher.dispatch(new EventMessage(UUID.randomUUID(), PaymentCompletedEvent.TYPE,
                json.writeValueAsString(event)));
    }

    /**
     * Sends a request with a mock access token whose subject is {@code asUser}.
     * Flushes and clears first, so each request sees the data as a fresh request would.
     */
    private ResultActions send(MockHttpServletRequestBuilder request, UUID asUser) throws Exception {
        entityManager.flush();
        entityManager.clear();
        return mvc.perform(request.with(jwt().jwt(token -> token.subject(asUser.toString()))));
    }
}
