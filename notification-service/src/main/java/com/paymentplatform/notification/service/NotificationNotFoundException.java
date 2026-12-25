package com.paymentplatform.notification.service;

import com.paymentplatform.common.web.ApiException;
import org.springframework.http.HttpStatus;

import java.util.UUID;

public class NotificationNotFoundException extends ApiException {

    /**
     * Builds a 404 response for a notification id that does not exist.
     * The shared ApiExceptionHandler turns it into a problem response.
     */
    public NotificationNotFoundException(UUID id) {
        super(HttpStatus.NOT_FOUND, "Notification " + id + " not found");
    }
}
