package com.paymentplatform.user;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The login flow end to end, with real signed tokens: register, log in, call the API with the access token,
 * refresh, detect reuse, log out. Runs against the local database; each test is rolled back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthTests {

    private static final String PASSWORD = "correct-horse-battery";

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    JdbcClient jdbc;
    @Autowired
    EntityManager entityManager;

    private final String email = "login-" + UUID.randomUUID() + "@example.com";
    private UUID userId;

    /**
     * Registers the user every test logs in as.
     * Registration needs no token.
     */
    @BeforeEach
    void register() throws Exception {
        String response = postJson("/api/users", Map.of("email", email, "fullName", "Asha Rao", "password", PASSWORD))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        userId = UUID.fromString(json.readTree(response).get("id").asString());
    }

    /**
     * Logging in returns a token pair, and the access token works on the API.
     * The token is a real RS256 JWT, checked by the service's own decoder.
     */
    @Test
    void loginReturnsTokensThatWork() throws Exception {
        JsonNode tokens = login(email, PASSWORD);

        assertThat(tokens.get("tokenType").asString()).isEqualTo("Bearer");
        assertThat(tokens.get("expiresIn").asLong()).isEqualTo(900);
        mvc.perform(get("/api/users/" + userId).header("Authorization", bearer(tokens)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    /**
     * The access token only opens the user's own record.
     * Another user's id gets 403, even with a valid token.
     */
    @Test
    void accessTokenOnlyOpensOwnRecord() throws Exception {
        JsonNode tokens = login(email, PASSWORD);

        mvc.perform(get("/api/users/" + UUID.randomUUID()).header("Authorization", bearer(tokens)))
                .andExpect(status().isForbidden());
    }

    /**
     * Wrong password and unknown email get the same 401 answer.
     * So the response does not reveal whether an email is registered.
     */
    @Test
    void refusesBadCredentialsWithoutRevealingWhichPart() throws Exception {
        postJson("/api/auth/login", Map.of("email", email, "password", "wrong-password"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
        postJson("/api/auth/login", Map.of("email", "nobody-" + UUID.randomUUID() + "@example.com",
                "password", PASSWORD))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
    }

    /**
     * Logging in accepts the email in any case, like registration does.
     * A@x.com and a@x.com are the same account.
     */
    @Test
    void emailIsCaseInsensitive() throws Exception {
        assertThat(login(email.toUpperCase(), PASSWORD).has("accessToken")).isTrue();
    }

    /**
     * A refresh token can be swapped once for a new pair; the new access token works.
     * Using the old refresh token again revokes the whole session, so the new one stops working too.
     */
    @Test
    void refreshRotatesTokensAndDetectsReuse() throws Exception {
        String first = login(email, PASSWORD).get("refreshToken").asString();

        JsonNode second = refresh(first).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString().transform(this::readTree);
        assertThat(second.get("refreshToken").asString()).isNotEqualTo(first);
        mvc.perform(get("/api/users/" + userId).header("Authorization", bearer(second)))
                .andExpect(status().isOk());

        refresh(first).andExpect(status().isUnauthorized());
        refresh(second.get("refreshToken").asString()).andExpect(status().isUnauthorized());
    }

    /**
     * After logout, the session's refresh token no longer works.
     * Logging out again is harmless and still answers 204.
     */
    @Test
    void logoutEndsTheSession() throws Exception {
        String refreshToken = login(email, PASSWORD).get("refreshToken").asString();

        postJson("/api/auth/logout", Map.of("refreshToken", refreshToken)).andExpect(status().isNoContent());
        postJson("/api/auth/logout", Map.of("refreshToken", refreshToken)).andExpect(status().isNoContent());
        refresh(refreshToken).andExpect(status().isUnauthorized());
    }

    /**
     * Refresh tokens are stored only as hashes.
     * The value handed to the client appears nowhere in the database.
     */
    @Test
    void storesOnlyRefreshTokenHashes() throws Exception {
        String refreshToken = login(email, PASSWORD).get("refreshToken").asString();
        entityManager.flush();

        assertThat(jdbc.sql("SELECT count(*) FROM refresh_tokens WHERE token_hash = ?").param(refreshToken)
                .query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM refresh_tokens WHERE user_id = ?").param(userId)
                .query(Long.class).single()).isEqualTo(1);
    }

    /**
     * The public key is published for other services, without any private parts.
     * "d" is the private exponent of an RSA key, so it must be absent.
     */
    @Test
    void publishesOnlyThePublicKey() throws Exception {
        mvc.perform(get("/.well-known/jwks.json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.keys[0].kty").value("RSA"))
                .andExpect(jsonPath("$.keys[0].kid").exists())
                .andExpect(jsonPath("$.keys[0].d").doesNotExist());
    }

    /**
     * Logs in and returns the parsed token response.
     * Fails the test unless the login succeeds.
     */
    private JsonNode login(String email, String password) throws Exception {
        return readTree(postJson("/api/auth/login", Map.of("email", email, "password", password))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    /**
     * Sends a refresh request with the given refresh token.
     * Returns the result so the caller can check the status.
     */
    private ResultActions refresh(String refreshToken) throws Exception {
        return postJson("/api/auth/refresh", Map.of("refreshToken", refreshToken));
    }

    /**
     * Posts a JSON body without any token.
     * Login, refresh, logout and registration are all open endpoints.
     */
    private ResultActions postJson(String path, Map<String, ?> body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    /**
     * Builds the Authorization header value from a token response.
     * The format every service expects: "Bearer <access token>".
     */
    private static String bearer(JsonNode tokens) {
        return "Bearer " + tokens.get("accessToken").asString();
    }

    /**
     * Parses a JSON response body.
     * Wraps the mapper so it can be used as a method reference.
     */
    private JsonNode readTree(String body) {
        return json.readTree(body);
    }
}
