package com.paymentplatform.user.auth;

import com.paymentplatform.user.User;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.UUID;

/**
 * Issues short-lived access tokens (JWTs signed with RS256). The subject is the user id, which every service
 * uses for its ownership checks. Short-lived, because a JWT cannot be revoked before it expires.
 */
@Component
class AccessTokenIssuer {

    private final JwtEncoder encoder;
    private final SigningKeys keys;
    private final AuthProperties properties;

    /**
     * Receives the encoder, the key (for its id) and the settings.
     * The private key itself stays inside the encoder.
     */
    AccessTokenIssuer(JwtEncoder encoder, SigningKeys keys, AuthProperties properties) {
        this.encoder = encoder;
        this.keys = keys;
        this.properties = properties;
    }

    /**
     * Creates a signed access token for the user, valid for platform.auth.access-token-ttl.
     * Carries the email and name too, so services can show them without calling user-service.
     */
    AccessToken issue(User user, Instant now) {
        Instant expiresAt = now.plus(properties.accessTokenTtl());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .issuer(properties.issuer())
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .claim("email", user.getEmail())
                .claim("name", user.getFullName())
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId(keys.signingKey().getKeyID()).build();
        return new AccessToken(encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(), expiresAt);
    }

    /** A signed token and when it stops working. */
    record AccessToken(String value, Instant expiresAt) {
    }
}
