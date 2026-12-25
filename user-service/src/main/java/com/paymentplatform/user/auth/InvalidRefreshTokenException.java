package com.paymentplatform.user.auth;

import com.paymentplatform.common.web.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidRefreshTokenException extends ApiException {

    /**
     * Builds a 401 response for a refresh token that is unknown, expired, used up or revoked.
     * The client should send the user back to the login screen.
     */
    public InvalidRefreshTokenException() {
        super(HttpStatus.UNAUTHORIZED, "Refresh token is invalid or expired; log in again");
    }
}
