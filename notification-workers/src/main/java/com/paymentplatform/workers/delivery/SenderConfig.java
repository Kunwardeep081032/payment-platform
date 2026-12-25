package com.paymentplatform.workers.delivery;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.Map;

/**
 * Assembles each channel's sender as a stack of decorators: deduplicate( retry( real sender ) ).
 * The only place that knows the order; every piece stays independent and testable on its own.
 */
@Configuration
class SenderConfig {

    /**
     * Builds the decorated sender for every channel.
     * To add a channel: write its real sender and add one line here.
     */
    @Bean
    Senders senders(JavaMailSender mail, RestClient providerClient, DeliveryLog deliveries, RetryPolicy retry,
                    @Value("${workers.email.from}") String from,
                    @Value("${workers.sms.url}") String smsUrl,
                    @Value("${workers.push.url}") String pushUrl) {
        return new Senders(Map.of(
                "EMAIL", decorate(new EmailSender(mail, from), deliveries, retry),
                "SMS", decorate(new SmsSender(providerClient, smsUrl), deliveries, retry),
                "PUSH", decorate(new PushSender(providerClient, pushUrl), deliveries, retry)));
    }

    /**
     * HTTP client for the SMS and push providers, with timeouts.
     * Without them, a provider that never answers would stall the worker indefinitely.
     */
    @Bean
    RestClient providerClient() {
        SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
        requests.setConnectTimeout(Duration.ofSeconds(3));
        requests.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().requestFactory(requests).build();
    }

    /**
     * Wraps a real sender in the retrying and deduplicating decorators.
     * Deduplication is outermost, so all retries happen under one claim.
     */
    private static NotificationSender decorate(NotificationSender sender, DeliveryLog deliveries, RetryPolicy retry) {
        return new DeduplicatingSender(new RetryingSender(sender, retry, Sleeper.THREAD), deliveries);
    }
}
