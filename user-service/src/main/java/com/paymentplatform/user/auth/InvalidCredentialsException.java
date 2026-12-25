package com.paymentplatform.user.auth;

import com.paymentplatform.common.web.ApiException;
import org.springframework.http.HttpStatus;

public class InvalidCredentialsException extends ApiException {

    /**
     * Builds a 401 response for a failed login.
     * One message for unknown email and wrong password alike, so attackers cannot tell which accounts exist.
     */
    public InvalidCredentialsException() {
        super(HttpStatus.UNAUTHORIZED, "Invalid email or password");
    }
}
