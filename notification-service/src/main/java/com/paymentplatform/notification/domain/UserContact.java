package com.paymentplatform.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * This service's copy of a user's contact details, kept up to date from user.registered and user.updated events.
 * Having a local copy means a notification can be addressed even when user-service is down.
 */
@Entity
@Table(name = "user_contacts")
public class UserContact {

    @Id
    private UUID userId;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false, length = 200)
    private String fullName;

    @Column(nullable = false)
    private Instant updatedAt;

    /**
     * Used only by Hibernate when loading a row.
     * Application code creates contacts with the public constructor.
     */
    protected UserContact() {
    }

    /**
     * Creates the contact for a newly registered user.
     * The id is user-service's id, not a new one.
     */
    public UserContact(UUID userId, String email, String fullName) {
        this.userId = userId;
        update(email, fullName);
    }

    /**
     * Replaces the details with the latest ones from user-service.
     * Events about one user arrive in order, so the newest event always wins.
     */
    public void update(String email, String fullName) {
        this.email = email;
        this.fullName = fullName;
        this.updatedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    /**
     * Returns the user-service id of this user.
     * Also the primary key of the table.
     */
    public UUID getUserId() {
        return userId;
    }

    /**
     * Returns the address email notifications go to.
     * Always present: user-service requires an email to register.
     */
    public String getEmail() {
        return email;
    }

    /**
     * Returns the user's name, used to say who paid whom.
     * Always present: user-service requires a name to register.
     */
    public String getFullName() {
        return fullName;
    }
}
