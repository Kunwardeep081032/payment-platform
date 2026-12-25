package com.paymentplatform.gateway.ratelimit;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Optional;

/**
 * Refuses requests over their rate limit with 429 before they are forwarded to a service. Runs after Spring
 * Security (order 0 vs -100), so the token is already checked and the logged-in user is known.
 */
@Component
@Order(0)
@ConditionalOnProperty(name = "gateway.rate-limit.enabled", matchIfMissing = true)
class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitRules rules;
    private final RateLimiter limiter;

    /**
     * Receives the rules (which policy, whose counter) and the limiter (the counting).
     * Separate, so either can change without the other.
     */
    RateLimitFilter(RateLimitRules rules, RateLimiter limiter) {
        this.rules = rules;
        this.limiter = limiter;
    }

    /**
     * Counts the request and either forwards it with X-RateLimit-* headers, or answers 429 with Retry-After.
     * The headers let well-behaved clients slow down before they are refused.
     */
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        RateLimitRules.Rule rule = rules.resolve(request, loggedInUser());
        RateLimitDecision decision = limiter.tryAcquire(rule.key(), rule.policy());
        response.setHeader("X-RateLimit-Limit", String.valueOf(decision.limit()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));
        if (decision.allowed()) {
            chain.doFilter(request, response);
            return;
        }
        long retryAfterSeconds = Math.max(1, (decision.retryAfter().toMillis() + 999) / 1000);
        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getWriter().write("{\"title\":\"Too Many Requests\",\"status\":429,"
                + "\"detail\":\"Rate limit exceeded; try again in " + retryAfterSeconds + " seconds\"}");
    }

    /**
     * Skips health checks, so monitoring can never be rate limited.
     * Everything else is counted.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return request.getRequestURI().startsWith("/actuator/");
    }

    /**
     * Returns the logged-in user's id (the token subject), or empty for anonymous requests.
     * Spring Security has already validated the token by the time this runs.
     */
    private static Optional<String> loggedInUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        return Optional.of(auth.getName());
    }
}
