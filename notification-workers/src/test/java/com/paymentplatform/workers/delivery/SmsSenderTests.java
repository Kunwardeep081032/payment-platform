package com.paymentplatform.workers.delivery;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** Covers HttpApiSender through SmsSender; PushSender differs only in the request body. */
class SmsSenderTests {

    private static final String URL = "http://sms.test/sms";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer provider = MockRestServiceServer.bindTo(builder).build();
    private final SmsSender sender = new SmsSender(builder.build(), URL);

    /**
     * Posts the number and text as JSON, and a 2xx answer counts as delivered.
     * Checks the request the provider receives, field by field.
     */
    @Test
    void postsTheMessageToTheProvider() {
        provider.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
                .andExpect(content().json("{\"to\":\"asha@example.com\","
                        + "\"text\":\"You received 100.00 INR from Ravi Kumar.\"}"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThat(sender.send(TestRequests.request("SMS"))).isEqualTo(DeliveryReceipt.sent());
        provider.verify();
    }

    /**
     * 5xx and 429 answers are retryable; the provider may recover or stop rate limiting.
     * Other 4xx answers are permanent, because the request itself is wrong.
     */
    @Test
    void sortsProviderErrors() {
        assertThat(retryableFor(HttpStatus.SERVICE_UNAVAILABLE)).isTrue();
        assertThat(retryableFor(HttpStatus.TOO_MANY_REQUESTS)).isTrue();
        assertThat(retryableFor(HttpStatus.BAD_REQUEST)).isFalse();
    }

    /**
     * Makes the fake provider answer with the status, and returns whether the failure was retryable.
     * Resets the fake provider first, so it can be called several times in one test.
     */
    private boolean retryableFor(HttpStatus status) {
        provider.reset();
        provider.expect(requestTo(URL)).andRespond(withStatus(status));
        try {
            sender.send(TestRequests.request("SMS"));
        } catch (DeliveryException e) {
            return e.isRetryable();
        }
        throw new AssertionError("Expected a DeliveryException for " + status);
    }
}
