package com.paymentplatform.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * One message to one user on one channel, caused by one event. Saved before it is handed to a worker,
 * so there is a record of every notification and its delivery status.
 */
@Entity
@Table(name = "notifications")
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    // The event that caused it; unique with user and channel, so one event cannot notify a user twice
    @Column(nullable = false, updatable = false)
    private UUID sourceEventId;

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 10)
    private Channel channel;

    @Column(nullable = false, updatable = false)
    private String recipient;

    @Column(updatable = false)
    private String subject;

    @Column(nullable = false, updatable = false, columnDefinition = "text")
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DeliveryStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(length = 500)
    private String lastError;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private Instant sentAt;

    /**
     * Used only by Hibernate when loading a row.
     * Application code creates notifications with the public constructor.
     */
    protected Notification() {
    }

    /**
     * Creates a PENDING notification, ready to hand to the channel's worker.
     * The recipient is the address on that channel, such as an email address.
     */
    public Notification(UUID sourceEventId, UUID userId, Channel channel, String recipient, String subject,
                        String body) {
        this.sourceEventId = sourceEventId;
        this.userId = userId;
        this.channel = channel;
        this.recipient = recipient;
        this.subject = subject;
        this.body = body;
        this.status = DeliveryStatus.PENDING;
        this.createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    /**
     * Returns the notification id.
     * Workers will use it to report delivery back to this service.
     */
    public UUID getId() {
        return id;
    }

    /**
     * Returns the user the notification is for.
     * Users list their notifications by this id.
     */
    public UUID getUserId() {
        return userId;
    }

    /**
     * Returns the channel the notification goes out on.
     * Decides which Kafka topic, and so which worker, delivers it.
     */
    public Channel getChannel() {
        return channel;
    }

    /**
     * Returns the address on the channel, such as an email address.
     * Copied at creation, so a later change of address does not rewrite history.
     */
    public String getRecipient() {
        return recipient;
    }

    /**
     * Returns the subject line, used by email.
     * May be null for channels without one.
     */
    public String getSubject() {
        return subject;
    }

    /**
     * Returns the message text.
     * Written in full at creation, so workers only deliver it and never compose it.
     */
    public String getBody() {
        return body;
    }

    /**
     * Returns whether the message was delivered.
     * Stays PENDING until delivery reports from the workers are handled.
     */
    public DeliveryStatus getStatus() {
        return status;
    }

    /**
     * Returns how many times a worker tried to deliver it.
     * Zero until delivery reports from the workers are handled.
     */
    public int getAttempts() {
        return attempts;
    }

    /**
     * Returns the last delivery error a worker reported.
     * Null while nothing has failed.
     */
    public String getLastError() {
        return lastError;
    }

    /**
     * Returns when the notification was created.
     * Notifications are listed newest first by this time.
     */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /**
     * Returns when the worker delivered it.
     * Null until it is SENT.
     */
    public Instant getSentAt() {
        return sentAt;
    }
}
