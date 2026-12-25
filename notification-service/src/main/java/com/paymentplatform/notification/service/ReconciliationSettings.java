package com.paymentplatform.notification.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Settings for reconciliation, from platform.notifications.reconciliation.*: a PENDING notification with no
 * report for stuckAfter is dispatched again, up to maxDispatches in total, then marked FAILED.
 */
@ConfigurationProperties("platform.notifications.reconciliation")
public record ReconciliationSettings(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("1m") Duration interval,
        @DefaultValue("15m") Duration stuckAfter,
        @DefaultValue("3") int maxDispatches,
        @DefaultValue("100") int batchSize) {
}
