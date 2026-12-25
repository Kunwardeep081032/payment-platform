package com.paymentplatform.ledger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DefaultProfileTests {

    @Autowired
    MockMvc mvc;

    @Test
    void requiresTokenAndHasNoTopUps() throws Exception {
        mvc.perform(get("/api/ledger/wallets/{id}", UUID.randomUUID())).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/ledger/top-ups").with(jwt()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
    }

    /**
     * A user may only see their own wallets; another user's id gets 403.
     * With their own id the request reaches the ledger, which answers 404 since this user has no wallet.
     */
    @Test
    void showsWalletsOnlyToTheirOwner() throws Exception {
        UUID me = UUID.randomUUID();
        mvc.perform(get("/api/ledger/wallets/{id}", UUID.randomUUID()).with(jwt().jwt(t -> t.subject(me.toString()))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/ledger/wallets/{id}", me).with(jwt().jwt(t -> t.subject(me.toString()))))
                .andExpect(status().isNotFound());
    }
}
