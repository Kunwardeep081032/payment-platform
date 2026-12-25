package com.paymentplatform.user.auth;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Publishes the public signing key, which every other service uses to check access tokens. */
@RestController
public class JwksController {

    private final SigningKeys keys;

    /**
     * Receives the signing keys.
     * Only their public half is ever served.
     */
    public JwksController(SigningKeys keys) {
        this.keys = keys;
    }

    /**
     * Returns the public key set in the standard JWKS format.
     * Services configured with jwk-set-uri fetch this once and cache it.
     */
    @GetMapping("/.well-known/jwks.json")
    public Map<String, Object> jwks() {
        return keys.publicJwks();
    }
}
