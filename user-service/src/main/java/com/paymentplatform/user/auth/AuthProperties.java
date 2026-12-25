package com.paymentplatform.user.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Login settings, from platform.auth.*. The signing key pair is given as PEM text (PKCS#8 private key, X.509
 * public key), normally through environment variables. Without one, a temporary key is generated at startup.
 */
@ConfigurationProperties("platform.auth")
public record AuthProperties(
        String issuer,
        @DefaultValue("15m") Duration accessTokenTtl,
        @DefaultValue("14d") Duration refreshTokenTtl,
        String privateKeyPem,
        String publicKeyPem) {
}
