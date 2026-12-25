package com.paymentplatform.notification.service;

import com.paymentplatform.notification.domain.Notification;
import com.paymentplatform.notification.domain.NotificationRepository;
import com.paymentplatform.notification.domain.UserContact;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Application service (facade) for notifications: fans each message out to every channel the user can be
 * reached on, saves a notification per channel and hands it to that channel's worker.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;
    private final ContactService contacts;
    private final List<NotificationChannel> channels;
    private final NotificationEventPublisher events;

    /**
     * Receives its collaborators; Spring passes every NotificationChannel bean.
     * So a new channel takes part without any change here.
     */
    public NotificationService(NotificationRepository notifications, ContactService contacts,
                               List<NotificationChannel> channels, NotificationEventPublisher events) {
        this.notifications = notifications;
        this.contacts = contacts;
        this.channels = channels;
        this.events = events;
    }

    /**
     * Creates and dispatches the notifications for the messages one event produced.
     * The event id is stored on each, so the same event can never notify a user twice on a channel.
     */
    @Transactional
    public void send(UUID sourceEventId, List<NotificationMessage> messages) {
        for (NotificationMessage message : messages) {
            Optional<UserContact> contact = contacts.find(message.userId());
            if (contact.isEmpty()) {
                // Retrying would block every later event on this partition, and the user may never exist
                log.warn("No contact details for user {}, skipping notification for event {}",
                        message.userId(), sourceEventId);
                continue;
            }
            sendOnEveryChannel(sourceEventId, message, contact.get());
        }
    }

    /**
     * Applies a worker's report that a notification was delivered.
     * A report for an unknown id is a bug retrying cannot fix, so it goes to the dead-letter topic.
     */
    @Transactional
    public void recordSent(UUID notificationId, int attempts, Instant sentAt) {
        requireForReport(notificationId).recordSent(attempts, sentAt);
    }

    /**
     * Applies a worker's report that it gave up on a notification.
     * The request is in the channel's dead-letter topic by then, ready to be inspected or replayed.
     */
    @Transactional
    public void recordFailed(UUID notificationId, int attempts, String error) {
        requireForReport(notificationId).recordFailed(attempts, error);
    }

    /**
     * Returns a user's most recent notifications, newest first.
     * An unknown user simply has none, so this never returns 404.
     */
    @Transactional(readOnly = true)
    public List<Notification> recent(UUID userId, int limit) {
        return notifications.findByUserIdOrderByCreatedAtDesc(userId, Limit.of(limit));
    }

    /**
     * Returns one notification by id.
     * Throws a 404 error if there is none.
     */
    @Transactional(readOnly = true)
    public Notification get(UUID id) {
        return notifications.findById(id).orElseThrow(() -> new NotificationNotFoundException(id));
    }

    /**
     * Loads the notification a delivery report is about.
     * Throws IllegalArgumentException if there is none, which the Kafka error handler does not retry.
     */
    private Notification requireForReport(UUID notificationId) {
        return notifications.findById(notificationId).orElseThrow(
                () -> new IllegalArgumentException("Delivery report for unknown notification " + notificationId));
    }

    /**
     * Saves and publishes one notification on each channel that has an address for the user.
     * Channels without an address, such as SMS today, are skipped.
     */
    private void sendOnEveryChannel(UUID sourceEventId, NotificationMessage message, UserContact contact) {
        for (NotificationChannel channel : channels) {
            channel.addressOf(contact).ifPresent(address -> {
                Notification notification = notifications.save(new Notification(sourceEventId,
                        message.userId(), channel.channel(), address, message.subject(), message.body()));
                events.notificationRequested(notification);
            });
        }
    }
}
