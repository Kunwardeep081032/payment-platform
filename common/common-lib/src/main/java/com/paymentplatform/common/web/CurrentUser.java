package com.paymentplatform.common.web;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

/**
 * Who is calling, taken from the validated JWT (its subject is the user id), and the ownership checks built on it.
 * In the "local" profile there is no login: requests are anonymous and these checks let everything through.
 */
@Component
public class CurrentUser {

    /**
     * Returns the id of the logged-in user, or empty for an anonymous request.
     * A token whose subject is not a user id is refused with 403, rather than treated as anonymous.
     */
    public Optional<UUID> id() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(auth.getName()));
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Token does not identify a user");
        }
    }

    /**
     * Allows the request only if the logged-in user is {@code userId}; otherwise answers 403.
     * Anonymous requests pass: they only reach this point in the "local" profile, where security is off.
     */
    public void requireSelf(UUID userId) {
        requireAnyOf(userId);
    }

    /**
     * Allows the request only if the logged-in user is one of the given users; otherwise answers 403.
     * Used where two users share a record, such as the payer and payee of a payment.
     */
    public void requireAnyOf(UUID... allowed) {
        id().ifPresent(me -> {
            if (Arrays.stream(allowed).noneMatch(me::equals)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "You do not have access to this resource");
            }
        });
    }
}
