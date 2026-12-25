package com.paymentplatform.user;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Runs against the local database. Each test is rolled back, so it leaves no data behind. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserApiTests {

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    JdbcClient jdbc;

    private final String email = "user-" + UUID.randomUUID() + "@example.com";

    @Test
    void registersUserAndSavesEvent() throws Exception {
        UUID id = register(email, "  Asha Rao ");

        send(get("/api/users/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.fullName").value("Asha Rao"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        assertThat(eventTypes(id)).containsExactly("user.registered");
        JsonNode payload = json.readTree(jdbc.sql("SELECT payload::text FROM outbox_events WHERE aggregate_id = ?")
                .param(id).query(String.class).single());
        assertThat(payload.get("userId").asString()).isEqualTo(id.toString());
        assertThat(payload.get("email").asString()).isEqualTo(email);
    }

    @Test
    void rejectsDuplicateEmailIgnoringCase() throws Exception {
        register(email, "First");

        send(post("/api/users"), body(email.toUpperCase(), "Second"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This email is already registered"));
    }

    @Test
    void reportsInvalidFields() throws Exception {
        send(post("/api/users"), body("not-an-email", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.fullName").exists());
    }

    @Test
    void renamesUserAndSavesEventOnlyWhenChanged() throws Exception {
        UUID id = register(email, "Old Name");

        for (int i = 0; i < 2; i++) {
            send(patch("/api/users/" + id), "{\"fullName\":\"New Name\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.fullName").value("New Name"));
        }

        assertThat(eventTypes(id)).containsExactly("user.registered", "user.updated");
    }

    @Test
    void returnsNotFoundForUnknownUserAndBadRequestForInvalidId() throws Exception {
        send(get("/api/users/" + UUID.randomUUID())).andExpect(status().isNotFound());
        send(get("/api/users/123")).andExpect(status().isBadRequest());
    }

    @Test
    void requiresTokenByDefault() throws Exception {
        mvc.perform(get("/api/users/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    private List<String> eventTypes(UUID userId) {
        return jdbc.sql("SELECT event_type FROM outbox_events WHERE aggregate_id = ? ORDER BY created_at")
                .param(userId).query(String.class).list();
    }

    private UUID register(String email, String fullName) throws Exception {
        String response = send(post("/api/users"), body(email, fullName))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(json.readTree(response).get("id").asString());
    }

    private String body(String email, String fullName) {
        return json.writeValueAsString(Map.of("email", email, "fullName", fullName));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        return send(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(jwt()));
    }
}
