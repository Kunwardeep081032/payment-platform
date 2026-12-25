package com.paymentplatform.user.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Repository pattern: refresh tokens are read and written only through this interface. */
interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    /**
     * Finds a token by the SHA-256 hash of its value.
     * The plain value is never stored, so this is the only way to look one up.
     */
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /**
     * Revokes every still-valid token of a login session, and returns how many.
     * Used for logout and when an old token is reused.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE RefreshToken t SET t.revokedAt = :now WHERE t.familyId = :familyId AND t.revokedAt IS NULL")
    int revokeFamily(UUID familyId, Instant now);
}
