package com.paymentplatform.payment.service;

import com.paymentplatform.common.web.ApiException;
import org.springframework.http.HttpStatus;

public class IdempotencyKeyReusedException extends ApiException {

    /**
     * Builds a 409 response for a key that was already used for a request with different details.
     * Returning the old record would hide a client bug, so the request is refused instead.
     */
    public IdempotencyKeyReusedException() {
        super(HttpStatus.CONFLICT, "This Idempotency-Key was already used for a different request");
    }
}
