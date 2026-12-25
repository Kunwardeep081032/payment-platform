package com.paymentplatform.gateway.ratelimit;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Decides which policy applies to a request and whose counter it uses. Login and registration are limited per
 * client IP, tightly, against password guessing; other requests per user when logged in, else per IP.
 */
@Component
class RateLimitRules {

    private final RateLimitProperties properties;

    /**
     * Receives the configured policies.
     * Changing limits is a configuration change, not a code change.
     */
    RateLimitRules(RateLimitProperties properties) {
        this.properties = properties;
    }

    /**
     * Returns the counter key and policy for a request; {@code userId} is the logged-in user, if any.
     * Uses the connection's address as the client IP; behind a load balancer, read X-Forwarded-For from it instead.
     */
    Rule resolve(HttpServletRequest request, Optional<String> userId) {
        String ip = request.getRemoteAddr();
        if (isLoginOrRegistration(request)) {
            return new Rule("auth:ip:" + ip, properties.auth());
        }
        return userId.map(id -> new Rule("user:" + id, properties.user()))
                .orElseGet(() -> new Rule("anonymous:ip:" + ip, properties.anonymous()));
    }

    /**
     * Tells whether the request logs in, refreshes, logs out or registers.
     * These are the endpoints password-guessing and sign-up spam target.
     */
    private static boolean isLoginOrRegistration(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/api/auth/")
                || (HttpMethod.POST.matches(request.getMethod()) && path.equals("/api/users"));
    }

    /** The counter to use and the policy to apply. */
    record Rule(String key, RateLimitProperties.Policy policy) {
    }
}
