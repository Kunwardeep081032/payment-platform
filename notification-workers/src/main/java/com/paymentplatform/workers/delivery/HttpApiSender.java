package com.paymentplatform.workers.delivery;

import com.paymentplatform.events.NotificationRequestedEvent;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Template method pattern: posts a JSON body to a provider's HTTP API and sorts the errors into retryable and
 * permanent. Subclasses only say what the body looks like; SMS and push share everything else.
 */
public abstract class HttpApiSender implements NotificationSender {

    private final RestClient http;
    private final String url;

    /**
     * Receives the HTTP client and the provider's endpoint.
     * The client should have timeouts, so a hung provider cannot stall the worker.
     */
    protected HttpApiSender(RestClient http, String url) {
        this.http = http;
        this.url = url;
    }

    /**
     * Posts the provider's request body and treats any 2xx answer as delivered.
     * 5xx, 429 and network errors are retryable; other 4xx answers mean the request itself is wrong.
     */
    @Override
    public final DeliveryReceipt send(NotificationRequestedEvent request) {
        try {
            http.post().uri(url).contentType(MediaType.APPLICATION_JSON).body(requestBody(request))
                    .retrieve().toBodilessEntity();
            return DeliveryReceipt.sent();
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().isSameCodeAs(HttpStatus.TOO_MANY_REQUESTS)) {
                throw DeliveryException.retryable("Provider is rate limiting us", e);
            }
            throw DeliveryException.permanent("Provider rejected the request: " + e.getStatusCode(), e);
        } catch (HttpServerErrorException e) {
            throw DeliveryException.retryable("Provider error: " + e.getStatusCode(), e);
        } catch (ResourceAccessException e) {
            throw DeliveryException.retryable("Provider unreachable: " + e.getMessage(), e);
        }
    }

    /**
     * Builds the JSON body the provider expects; the step each subclass fills in.
     * Any object Jackson can serialize will do, such as a Map.
     */
    protected abstract Object requestBody(NotificationRequestedEvent request);
}
