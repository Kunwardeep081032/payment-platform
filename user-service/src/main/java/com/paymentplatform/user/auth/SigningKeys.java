package com.paymentplatform.user.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Map;

/**
 * The RSA key pair that signs access tokens. Only user-service holds the private half; the public half is
 * published at /.well-known/jwks.json so every other service can check tokens without calling user-service.
 */
@Component
public class SigningKeys {

    private static final Logger log = LoggerFactory.getLogger(SigningKeys.class);

    private final RSAKey key;

    /**
     * Loads the key pair from configuration, or generates one if none is configured.
     * A generated key is lost on restart, which logs everyone out, so it is only fit for local development.
     */
    public SigningKeys(AuthProperties properties) {
        this.key = properties.privateKeyPem() == null || properties.privateKeyPem().isBlank()
                ? generate()
                : load(properties.privateKeyPem(), properties.publicKeyPem());
    }

    /**
     * Returns the full key, private half included, for signing.
     * Never expose this outside the token issuer.
     */
    RSAKey signingKey() {
        return key;
    }

    /**
     * Returns the public half, for checking signatures in this service.
     * Other services fetch the same key from the JWKS endpoint.
     */
    RSAPublicKey publicKey() {
        try {
            return key.toRSAPublicKey();
        } catch (JOSEException e) {
            throw new IllegalStateException("Invalid signing key", e);
        }
    }

    /**
     * Returns the public key set as JSON, ready to serve at /.well-known/jwks.json.
     * toPublicJWKSet drops the private half, so it is safe to publish.
     */
    Map<String, Object> publicJwks() {
        return new JWKSet(key).toPublicJWKSet().toJSONObject();
    }

    /**
     * Generates a 2048-bit RSA key pair, named by its thumbprint.
     * Logs a warning, because tokens signed with it stop working when the service restarts.
     */
    private static RSAKey generate() {
        log.warn("No platform.auth.private-key-pem configured: generated a temporary signing key. "
                + "Tokens will stop working when user-service restarts.");
        try {
            return new RSAKeyGenerator(2048).keyIDFromThumbprint(true).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException("Could not generate a signing key", e);
        }
    }

    /**
     * Builds the key from PEM text, named by its thumbprint so each key pair gets a stable id.
     * Fails at startup if either half is missing or malformed.
     */
    private static RSAKey load(String privatePem, String publicPem) {
        if (publicPem == null || publicPem.isBlank()) {
            throw new IllegalStateException("platform.auth.public-key-pem is required with the private key");
        }
        try {
            KeyFactory rsa = KeyFactory.getInstance("RSA");
            RSAPrivateKey privateKey = (RSAPrivateKey) rsa.generatePrivate(new PKCS8EncodedKeySpec(der(privatePem)));
            RSAPublicKey publicKey = (RSAPublicKey) rsa.generatePublic(new X509EncodedKeySpec(der(publicPem)));
            return new RSAKey.Builder(publicKey).privateKey(privateKey).keyIDFromThumbprint().build();
        } catch (GeneralSecurityException | JOSEException e) {
            throw new IllegalStateException("Invalid signing key in platform.auth", e);
        }
    }

    /**
     * Strips the PEM header, footer and line breaks and decodes the Base64 body.
     * Accepts keys with literal "\n" sequences, as they often appear in environment variables.
     */
    private static byte[] der(String pem) {
        String body = pem.replace("\\n", "\n").replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(body);
    }
}
