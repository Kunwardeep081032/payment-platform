package com.paymentplatform.user.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Issues, rotates and revokes refresh tokens. Rotation: every refresh uses up the token and returns a new one.
 * If a used-up token is presented again, someone else has a copy, so the whole login session is revoked.
 */
@Component
class RefreshTokens {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokens.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenRepository tokens;
    private final AuthProperties properties;

    /**
     * Receives the repository and the settings (token lifetime).
     * Callers must already be in a transaction.
     */
    RefreshTokens(RefreshTokenRepository tokens, AuthProperties properties) {
        this.tokens = tokens;
        this.properties = properties;
    }

    /**
     * Creates a token for a user in the given login session and returns its plain value.
     * 256 random bits, so it cannot be guessed; only its hash is stored.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    String issue(UUID userId, UUID familyId, Instant now) {
        byte[] random = new byte[32];
        RANDOM.nextBytes(random);
        String value = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        tokens.save(new RefreshToken(userId, familyId, hash(value), now, now.plus(properties.refreshTokenTtl())));
        return value;
    }

    /**
     * Uses up a valid token and returns it, so the caller can issue a successor in the same family.
     * A reused token revokes its family; the revocation is kept even though this method then throws.
     */
    @Transactional(propagation = Propagation.MANDATORY, noRollbackFor = InvalidRefreshTokenException.class)
    RefreshToken consume(String value, Instant now) {
        RefreshToken token = tokens.findByTokenHash(hash(value)).orElseThrow(InvalidRefreshTokenException::new);
        if (token.isRevoked()) {
            int revoked = tokens.revokeFamily(token.getFamilyId(), now);
            log.warn("Reuse of a used refresh token for user {}: revoked {} tokens of its session",
                    token.getUserId(), revoked);
            throw new InvalidRefreshTokenException();
        }
        if (token.isExpired(now)) {
            throw new InvalidRefreshTokenException();
        }
        token.revoke(now);
        return token;
    }

    /**
     * Revokes the whole login session the token belongs to (logout).
     * Unknown tokens are ignored, so logging out twice is harmless.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    void revokeSession(String value, Instant now) {
        tokens.findByTokenHash(hash(value)).ifPresent(token -> tokens.revokeFamily(token.getFamilyId(), now));
    }

    /**
     * Returns the SHA-256 hash of a token value as 64 hex characters.
     * A fast hash is enough here: the value is random, so there is nothing to guess.
     */
    private static String hash(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is always available", e);
        }
    }
}
