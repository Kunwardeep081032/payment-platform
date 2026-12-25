package com.paymentplatform.user;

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

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false, length = 200)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UserStatus status;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    // BCrypt hash; null only for users registered before login existed
    @Column(length = 100)
    private String passwordHash;

    protected User() {
    }

    /**
     * Creates an ACTIVE user with an already hashed password.
     * The plain password never reaches this class.
     */
    public User(String email, String fullName, String passwordHash) {
        this.email = email;
        this.fullName = fullName;
        this.passwordHash = passwordHash;
        this.status = UserStatus.ACTIVE;
        this.createdAt = now();
        this.updatedAt = this.createdAt;
    }

    public void rename(String fullName) {
        this.fullName = fullName;
        this.updatedAt = now();
    }

    // PostgreSQL stores microseconds, so drop the extra precision before returning it to clients
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public UUID getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getFullName() {
        return fullName;
    }

    public UserStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /**
     * Returns the BCrypt hash of the password, or null if the user has none.
     * Only the login code reads it, to check a password.
     */
    public String getPasswordHash() {
        return passwordHash;
    }

    /**
     * Tells whether this user may log in: the account is ACTIVE and has a password.
     * Suspended and closed accounts keep their data but cannot get new tokens.
     */
    public boolean canLogIn() {
        return status == UserStatus.ACTIVE && passwordHash != null;
    }
}
