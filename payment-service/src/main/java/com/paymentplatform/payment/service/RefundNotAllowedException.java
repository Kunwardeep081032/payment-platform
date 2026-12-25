package com.paymentplatform.payment.service;

import com.paymentplatform.common.web.ApiException;
import org.springframework.http.HttpStatus;

public class RefundNotAllowedException extends ApiException {

    /**
     * Builds a 409 response when a refund rule refuses the request.
     * The message says which rule, and is safe to show to the client.
     */
    public RefundNotAllowedException(String message) {
        super(HttpStatus.CONFLICT, message);
    }
}
