package com.paymentplatform.payment.service;

import com.paymentplatform.common.web.ApiException;
import org.springframework.http.HttpStatus;

import java.util.UUID;

public class PaymentNotFoundException extends ApiException {

    /**
     * Builds a 404 response for a payment id that does not exist.
     * The shared ApiExceptionHandler turns it into a problem response.
     */
    public PaymentNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "Payment " + id + " not found");
    }
}
