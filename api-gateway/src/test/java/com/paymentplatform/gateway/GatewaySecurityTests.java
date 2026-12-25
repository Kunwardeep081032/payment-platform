package com.paymentplatform.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The gateway's token check, with the default (production) security rules. */
@SpringBootTest
@AutoConfigureMockMvc
class GatewaySecurityTests {

    @Autowired
    MockMvc mvc;

    /**
     * Requests to services are refused with 401 before being forwarded when they carry no token.
     * So a service is never reached by an anonymous caller through the gateway.
     */
    @Test
    void refusesServiceRequestsWithoutToken() throws Exception {
        mvc.perform(get("/api/payments/123")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/ledger/wallets/123")).andExpect(status().isUnauthorized());
    }

    /**
     * The health endpoint is open, so monitoring needs no token.
     * It may report DOWN in tests (Redis is not running), but it is never 401.
     */
    @Test
    void leavesHealthOpen() throws Exception {
        int status = mvc.perform(get("/actuator/health")).andReturn().getResponse().getStatus();

        assertThat(status).isNotEqualTo(401);
    }
}
