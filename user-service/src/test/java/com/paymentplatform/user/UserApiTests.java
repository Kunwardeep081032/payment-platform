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

/**
 * Runs against the local database with security on, as in production. Each test is rolled back.
 * Requests carry a mock token whose subject is the user making the call.
 */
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

    /**
     * Registration needs no token, saves the user and announces user.registered.
     * The password is neither returned nor put in the event.
     */
    @Test
    void registersUserAndSavesEvent() throws Exception {
        UUID id = register(email, "  Asha Rao ");

        send(get("/api/users/" + id), id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.fullName").value("Asha Rao"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.password").doesNotExist());

        assertThat(eventTypes(id)).containsExactly("user.registered");
        JsonNode payload = json.readTree(jdbc.sql("SELECT payload::text FROM outbox_events WHERE aggregate_id = ?")
                .param(id).query(String.class).single());
        assertThat(payload.get("userId").asString()).isEqualTo(id.toString());
        assertThat(payload.get("email").asString()).isEqualTo(email);
        assertThat(payload.has("password")).isFalse();
    }

    /**
     * The password is stored as a BCrypt hash, never as typed.
     * BCrypt hashes start with $2 and differ from the password.
     */
    @Test
    void storesOnlyAPasswordHash() throws Exception {
        UUID id = register(email, "Asha Rao");

        String stored = jdbc.sql("SELECT password_hash FROM users WHERE id = ?").param(id).query(String.class)
                .single();
        assertThat(stored).startsWith("$2").doesNotContain("correct-horse");
    }

    /**
     * An email that differs only in case is the same account.
     * The second registration is refused with 409.
     */
    @Test
    void rejectsDuplicateEmailIgnoringCase() throws Exception {
        register(email, "First");

        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content(body(email.toUpperCase(), "Second", "correct-horse-battery")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("This email is already registered"));
    }

    /**
     * Invalid fields are all reported at once, by name.
     * Passwords must be 8 to 72 characters.
     */
    @Test
    void reportsInvalidFields() throws Exception {
        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content(body("not-an-email", " ", "short")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.fullName").exists())
                .andExpect(jsonPath("$.errors.password").exists());
    }

    /**
     * Renaming saves user.updated, but only when the name actually changes.
     * Repeating the same rename is harmless.
     */
    @Test
    void renamesUserAndSavesEventOnlyWhenChanged() throws Exception {
        UUID id = register(email, "Old Name");

        for (int i = 0; i < 2; i++) {
            send(patch("/api/users/" + id), id, "{\"fullName\":\"New Name\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.fullName").value("New Name"));
        }

        assertThat(eventTypes(id)).containsExactly("user.registered", "user.updated");
    }

    /**
     * Users may read and change only their own record; anyone else gets 403.
     * The record is unchanged after the refused rename.
     */
    @Test
    void refusesAccessToSomeoneElsesRecord() throws Exception {
        UUID id = register(email, "Asha Rao");
        UUID someoneElse = UUID.randomUUID();

        send(get("/api/users/" + id), someoneElse).andExpect(status().isForbidden());
        send(patch("/api/users/" + id), someoneElse, "{\"fullName\":\"Hacked\"}").andExpect(status().isForbidden());

        send(get("/api/users/" + id), id).andExpect(jsonPath("$.fullName").value("Asha Rao"));
    }

    /**
     * An unknown id gets 404 and a malformed id 400.
     * The token's subject matches the path, so the ownership check passes first.
     */
    @Test
    void returnsNotFoundForUnknownUserAndBadRequestForInvalidId() throws Exception {
        UUID unknown = UUID.randomUUID();
        send(get("/api/users/" + unknown), unknown).andExpect(status().isNotFound());
        send(get("/api/users/123"), unknown).andExpect(status().isBadRequest());
    }

    /**
     * Without a token, everything except registration is refused with 401.
     * This is the production default; only the "local" profile turns it off.
     */
    @Test
    void requiresTokenByDefault() throws Exception {
        mvc.perform(get("/api/users/" + UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    /**
     * Lists the types of events saved in the outbox for a user, oldest first.
     * Used to check which events a request produced.
     */
    private List<String> eventTypes(UUID userId) {
        return jdbc.sql("SELECT event_type FROM outbox_events WHERE aggregate_id = ? ORDER BY created_at")
                .param(userId).query(String.class).list();
    }

    /**
     * Registers a user without a token, as a new user would, and returns the new id.
     * Checks the 201 response and its Location header on the way.
     */
    private UUID register(String email, String fullName) throws Exception {
        String response = mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content(body(email, fullName, "correct-horse-battery")))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(json.readTree(response).get("id").asString());
    }

    /**
     * Builds a registration body as JSON.
     * Takes the password too, so tests can send invalid ones.
     */
    private String body(String email, String fullName, String password) {
        return json.writeValueAsString(Map.of("email", email, "fullName", fullName, "password", password));
    }

    /**
     * Sends a request with a JSON body as the given user.
     * See {@link #send(MockHttpServletRequestBuilder, UUID)}.
     */
    private ResultActions send(MockHttpServletRequestBuilder request, UUID asUser, String body) throws Exception {
        return send(request.contentType(MediaType.APPLICATION_JSON).content(body), asUser);
    }

    /**
     * Sends a request with a mock access token whose subject is {@code asUser}.
     * The mock skips signature checks; AuthTests covers real tokens end to end.
     */
    private ResultActions send(MockHttpServletRequestBuilder request, UUID asUser) throws Exception {
        return mvc.perform(request.with(jwt().jwt(token -> token.subject(asUser.toString()))));
    }
}
