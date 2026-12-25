package com.paymentplatform.workers.delivery;

import com.paymentplatform.events.NotificationRequestedEvent;
import org.springframework.web.client.RestClient;

import java.util.Map;

/** Sends SMS through the (mock) SMS provider API. No SMS is requested yet: users have no phone numbers. */
public class SmsSender extends HttpApiSender {

    /**
     * Receives the HTTP client and the SMS API endpoint.
     * Built by SenderConfig, which wraps it in the decorators.
     */
    public SmsSender(RestClient http, String url) {
        super(http, url);
    }

    /**
     * Sends the phone number and the text; SMS has no subject line.
     * The field names follow the mock API's stub in infra/mock-apis.
     */
    @Override
    protected Object requestBody(NotificationRequestedEvent request) {
        return Map.of("to", request.recipient(), "text", request.body());
    }
}
