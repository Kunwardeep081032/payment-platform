package com.paymentplatform.notification;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class DefaultProfileTests {

    @Autowired
    MockMvc mvc;

    /**
     * Without the "local" profile every request needs a JWT.
     * With a token the request reaches the controller, which answers 404 for an unknown notification.
     */
    @Test
    void requiresToken() throws Exception {
        UUID unknown = UUID.randomUUID();
        mvc.perform(get("/api/notifications/{id}", unknown)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/notifications/{id}", unknown).with(jwt())).andExpect(status().isNotFound());
    }

    /**
     * A user may only list their own notifications; another user's id gets 403.
     * Their own (empty) inbox answers 200.
     */
    @Test
    void showsInboxOnlyToItsOwner() throws Exception {
        UUID me = UUID.randomUUID();
        mvc.perform(get("/api/notifications").param("userId", UUID.randomUUID().toString())
                        .with(jwt().jwt(t -> t.subject(me.toString()))))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/notifications").param("userId", me.toString())
                        .with(jwt().jwt(t -> t.subject(me.toString()))))
                .andExpect(status().isOk());
    }
}
