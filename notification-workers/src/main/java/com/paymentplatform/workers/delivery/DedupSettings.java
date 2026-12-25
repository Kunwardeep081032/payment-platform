package com.paymentplatform.workers.delivery;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Timings for deduplication, from workers.dedup.*. claimTimeout must exceed the longest delivery including
 * retries, or a second worker could take over a delivery that is still running.
 */
@ConfigurationProperties("workers.dedup")
public record DedupSettings(Duration claimTimeout, Duration rememberSentFor) {
}
