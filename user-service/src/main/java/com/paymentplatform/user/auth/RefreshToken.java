package com.paymentplatform.user.auth;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/**
 * A refresh token as stored: only its SHA-256 hash, so the database never holds a usable token.
 * Tokens from one login share a family id; replacing or revoking a token never deletes it, which is what makes
 * reuse of an old token detectable.
 */
@Entity
@Table(name = "refresh_tokens")
class RefreshToken {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, updatable = false)
    private UUID familyId;

    @Column(nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Column(nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Instant revokedAt;

    /**
     * Used only by Hibernate when loading a row.
     * Application code creates tokens with the other constructor.
     */
    protected RefreshToken() {
    }

    /**
     * Records a newly issued token by its hash.
     * The plain token is returned to the client once and never stored.
     */
    RefreshToken(UUID userId, UUID familyId, String tokenHash, Instant createdAt, Instant expiresAt) {
        this.userId = userId;
        this.familyId = familyId;
        this.tokenHash = tokenHash;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    /**
     * Tells whether the token was already used, logged out or revoked.
     * Presenting a revoked token is treated as theft.
     */
    boolean isRevoked() {
        return revokedAt != null;
    }

    /**
     * Tells whether the token is past its expiry time.
     * Expired tokens are refused, but are not a sign of theft.
     */
    boolean isExpired(Instant now) {
        return !now.isBefore(expiresAt);
    }

    /**
     * Marks the token as used up.
     * Kept rather than deleted, so a later attempt to reuse it is recognized.
     */
    void revoke(Instant now) {
        revokedAt = now;
    }

    /**
     * Returns the user the token belongs to.
     * New tokens issued from it are for the same user.
     */
    UUID getUserId() {
        return userId;
    }

    /**
     * Returns the login session the token belongs to.
     * Logout and theft detection revoke the whole family.
     */
    UUID getFamilyId() {
        return familyId;
    }
}
