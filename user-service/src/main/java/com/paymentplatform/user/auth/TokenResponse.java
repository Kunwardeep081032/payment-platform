package com.paymentplatform.user.auth;

/**
 * What a successful login or refresh returns. Send accessToken as "Authorization: Bearer ..." on every request;
 * when it expires, send refreshToken to POST /api/auth/refresh for a new pair.
 */
public record TokenResponse(
        String accessToken, String tokenType, long expiresIn, String refreshToken, long refreshExpiresIn) {
}
