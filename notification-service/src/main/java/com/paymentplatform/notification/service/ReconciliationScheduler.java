package com.paymentplatform.notification.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Runs reconciliation on a timer. Separate from NotificationReconciler, so tests can switch the timer off
 * (platform.notifications.reconciliation.enabled=false) and still call the reconciler directly.
 */
@Component
@ConditionalOnProperty(name = "platform.notifications.reconciliation.enabled", matchIfMissing = true)
class ReconciliationScheduler {

    private final NotificationReconciler reconciler;

    /**
     * Receives the reconciler that does the work.
     * This class only decides when it runs.
     */
    ReconciliationScheduler(NotificationReconciler reconciler) {
        this.reconciler = reconciler;
    }

    /**
     * Reconciles batches until none is full, then waits for the next interval.
     * Scheduling is switched on by common-lib's MessagingConfig.
     */
    @Scheduled(fixedDelayString = "${platform.notifications.reconciliation.interval:1m}")
    void run() {
        ReconciliationSettings settings = reconciler.settings();
        while (reconciler.reconcile(Instant.now()) == settings.batchSize()) {
            // A full batch means more may be waiting; each batch is its own transaction
        }
    }
}
