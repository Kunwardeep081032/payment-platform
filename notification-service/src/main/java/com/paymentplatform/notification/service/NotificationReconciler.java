package com.paymentplatform.notification.service;

import com.paymentplatform.notification.domain.Notification;
import com.paymentplatform.notification.domain.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Finds notifications that never got a delivery report, for example because a worker crashed, its report was
 * lost, or the request sat in a stopped topic, and asks for them again. Gives up after maxDispatches, so nothing
 * stays PENDING forever. Workers deduplicate, so asking again never sends a message twice.
 */
@Service
public class NotificationReconciler {

    private static final Logger log = LoggerFactory.getLogger(NotificationReconciler.class);

    private final NotificationRepository notifications;
    private final NotificationEventPublisher events;
    private final ReconciliationSettings settings;

    /**
     * Receives the repository, the publisher used for first dispatches, and the settings.
     * Republishing goes through the same port as the first request, so workers cannot tell them apart.
     */
    public NotificationReconciler(NotificationRepository notifications, NotificationEventPublisher events,
                                  ReconciliationSettings settings) {
        this.notifications = notifications;
        this.events = events;
        this.settings = settings;
    }

    /**
     * Handles one batch of notifications awaiting a report for longer than stuckAfter, and returns how many.
     * Takes the time as a parameter so tests can move the clock forward instead of waiting.
     */
    @Transactional
    public int reconcile(Instant now) {
        List<Notification> stuck = notifications.lockAwaitingReport(now.minus(settings.stuckAfter()),
                settings.batchSize());
        for (Notification notification : stuck) {
            if (notification.getDispatchCount() >= settings.maxDispatches()) {
                notification.giveUp("No delivery report after " + notification.getDispatchCount() + " dispatches");
                log.warn("Gave up on notification {}: no delivery report", notification.getId());
            } else {
                notification.redispatch();
                events.notificationRequested(notification);
            }
        }
        return stuck.size();
    }

    /**
     * Returns the settings in use.
     * The scheduler reads the batch size from here to know when to stop.
     */
    ReconciliationSettings settings() {
        return settings;
    }
}
