package com.paymentplatform.workers.delivery;

import com.paymentplatform.events.NotificationRequestedEvent;
import org.springframework.web.client.RestClient;

import java.util.HashMap;
import java.util.Map;

/** Sends push notifications through the (mock) push provider API. None is requested yet: no devices exist. */
public class PushSender extends HttpApiSender {

    /**
     * Receives the HTTP client and the push API endpoint.
     * Built by SenderConfig, which wraps it in the decorators.
     */
    public PushSender(RestClient http, String url) {
        super(http, url);
    }

    /**
     * Sends the device token, the title and the text.
     * Uses a HashMap because the title may be null, which Map.of does not allow.
     */
    @Override
    protected Object requestBody(NotificationRequestedEvent request) {
        Map<String, Object> body = new HashMap<>();
        body.put("deviceToken", request.recipient());
        body.put("title", request.subject());
        body.put("body", request.body());
        return body;
    }
}
