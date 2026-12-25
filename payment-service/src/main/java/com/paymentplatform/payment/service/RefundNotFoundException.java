package com.paymentplatform.payment.service;

import com.paymentplatform.common.web.ApiException;
import org.springframework.http.HttpStatus;

import java.util.UUID;

public class RefundNotFoundException extends ApiException {

    /**
     * Builds a 404 response for a refund that does not exist under the given payment.
     * The shared ApiExceptionHandler turns it into a problem response.
     */
    public RefundNotFoundException(UUID paymentId, UUID refundId) {
        super(HttpStatus.NOT_FOUND, "Payment " + paymentId + " has no refund " + refundId);
    }
}
