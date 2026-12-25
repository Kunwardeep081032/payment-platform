package com.paymentplatform.gateway.ratelimit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Plain unit tests: a fake limiter stands in for Redis, so no Redis or Spring context is needed. */
class RateLimitFilterTests {

    private static final RateLimitProperties.Policy AUTH = new RateLimitProperties.Policy(10, Duration.ofMinutes(1));
    private static final RateLimitProperties.Policy USER = new RateLimitProperties.Policy(120, Duration.ofMinutes(1));
    private static final RateLimitProperties.Policy ANONYMOUS =
            new RateLimitProperties.Policy(60, Duration.ofMinutes(1));

    private final List<String> keysCounted = new ArrayList<>();
    private boolean allow = true;
    private final RateLimiter fakeLimiter = (key, policy) -> {
        keysCounted.add(key + " @" + policy.limit());
        return allow ? new RateLimitDecision(true, policy.limit(), policy.limit() - 1, Duration.ofSeconds(30))
                : new RateLimitDecision(false, policy.limit(), 0, Duration.ofMillis(12_300));
    };
    private final RateLimitFilter filter = new RateLimitFilter(
            new RateLimitRules(new RateLimitProperties(true, AUTH, USER, ANONYMOUS)), fakeLimiter);

    /**
     * Clears the logged-in user set by some tests.
     * Security context is per thread, so it would leak into the next test otherwise.
     */
    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    /**
     * A request within the limit is forwarded, with headers telling the client where it stands.
     * The client can slow down before it is refused.
     */
    @Test
    void forwardsRequestsWithinTheLimit() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = run(request("GET", "/api/payments/1"), chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(response.getHeader("X-RateLimit-Limit")).isEqualTo("60");
        assertThat(response.getHeader("X-RateLimit-Remaining")).isEqualTo("59");
    }

    /**
     * A request over the limit is answered with 429 and Retry-After, and never forwarded.
     * Retry-After rounds up to whole seconds: 12.3 seconds becomes 13.
     */
    @Test
    void refusesRequestsOverTheLimit() throws Exception {
        allow = false;
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = run(request("GET", "/api/payments/1"), chain);

        assertThat(chain.getRequest()).isNull();
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("13");
        assertThat(response.getContentAsString()).contains("try again in 13 seconds");
    }

    /**
     * Login and registration use the strict auth policy, counted per client IP, even when logged in.
     * That is what stops password guessing from one address.
     */
    @Test
    void limitsLoginAndRegistrationPerIp() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(loggedIn("6f1c0a9e-0000-0000-0000-000000000001"));
        run(request("POST", "/api/auth/login"), new MockFilterChain());
        run(request("POST", "/api/users"), new MockFilterChain());

        assertThat(keysCounted).containsExactly("auth:ip:203.0.113.7 @10", "auth:ip:203.0.113.7 @10");
    }

    /**
     * Other requests from a logged-in user count against that user, wherever they come from.
     * Anonymous requests count against the client IP.
     */
    @Test
    void limitsOtherRequestsPerUserOrIp() throws Exception {
        run(request("GET", "/api/users/1"), new MockFilterChain());
        SecurityContextHolder.getContext().setAuthentication(loggedIn("6f1c0a9e-0000-0000-0000-000000000001"));
        run(request("GET", "/api/users/1"), new MockFilterChain());

        assertThat(keysCounted).containsExactly("anonymous:ip:203.0.113.7 @60",
                "user:6f1c0a9e-0000-0000-0000-000000000001 @120");
    }

    /**
     * Health checks are never counted or refused.
     * Monitoring must keep working even when clients are being throttled.
     */
    @Test
    void neverLimitsHealthChecks() throws Exception {
        allow = false;
        MockFilterChain chain = new MockFilterChain();
        run(request("GET", "/actuator/health"), chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(keysCounted).isEmpty();
    }

    /**
     * Runs the filter on one request and returns the response.
     * The chain records whether the request was forwarded.
     */
    private MockHttpServletResponse run(MockHttpServletRequest request, MockFilterChain chain) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }

    /**
     * Builds a request from a fixed client address.
     * The address is from the documentation range, so it can never be a real client.
     */
    private static MockHttpServletRequest request(String method, String path) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr("203.0.113.7");
        return request;
    }

    /**
     * Builds an authenticated user with the given id, as Spring Security would after checking a token.
     * TestingAuthenticationToken is Spring Security's ready-made test double.
     */
    private static TestingAuthenticationToken loggedIn(String userId) {
        TestingAuthenticationToken token = new TestingAuthenticationToken(userId, null, "ROLE_USER");
        token.setAuthenticated(true);
        return token;
    }
}
