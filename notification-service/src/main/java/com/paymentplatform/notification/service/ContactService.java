package com.paymentplatform.notification.service;

import com.paymentplatform.notification.domain.UserContact;
import com.paymentplatform.notification.domain.UserContactRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

/** Keeps the local copy of users' contact details and answers questions about it. */
@Service
public class ContactService {

    private final UserContactRepository contacts;

    /**
     * Receives the contact repository.
     * Other classes go through this service rather than the repository.
     */
    public ContactService(UserContactRepository contacts) {
        this.contacts = contacts;
    }

    /**
     * Creates or updates a user's contact details from a user-service event.
     * Registration and later changes are handled the same way, so either may arrive first after a reset.
     */
    @Transactional
    public void save(UUID userId, String email, String fullName) {
        contacts.findById(userId).ifPresentOrElse(
                contact -> contact.update(email, fullName),
                () -> contacts.save(new UserContact(userId, email, fullName)));
    }

    /**
     * Returns a user's contact details, if this service has heard of the user.
     * Empty for ids that never registered, which clients can send while there is no login.
     */
    @Transactional(readOnly = true)
    public Optional<UserContact> find(UUID userId) {
        return contacts.findById(userId);
    }

    /**
     * Returns the user's name for use in a message, or a neutral phrase if the user is unknown.
     * So a message to one user can still be written when the other user is unknown.
     */
    @Transactional(readOnly = true)
    public String nameOf(UUID userId) {
        return find(userId).map(UserContact::getFullName).orElse("another user");
    }
}
