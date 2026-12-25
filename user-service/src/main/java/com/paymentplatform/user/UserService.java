package com.paymentplatform.user;

import com.paymentplatform.common.messaging.Outbox;
import com.paymentplatform.events.UserRegisteredEvent;
import com.paymentplatform.events.UserUpdatedEvent;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class UserService {

    private static final String UNIQUE_EMAIL = "uq_users_email";

    private final UserRepository users;
    private final Outbox outbox;
    private final PasswordEncoder passwordEncoder;

    /**
     * Receives the repository, the outbox and the password encoder (BCrypt).
     * The encoder is an interface, so the hashing algorithm can change without touching this class.
     */
    public UserService(UserRepository users, Outbox outbox, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.outbox = outbox;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Registers a user with a hashed password and announces them with user.registered.
     * The password itself is not stored and not put in the event.
     */
    @Transactional
    public User register(String email, String fullName, String password) {
        User user = saveNew(new User(email, fullName, passwordEncoder.encode(password)));
        outbox.add(UserRegisteredEvent.TYPE, user.getId(),
                new UserRegisteredEvent(user.getId(), user.getEmail(), user.getFullName()));
        return user;
    }

    @Transactional(readOnly = true)
    public User get(UUID id) {
        return users.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }

    @Transactional
    public User rename(UUID id, String fullName) {
        User user = get(id);
        if (!user.getFullName().equals(fullName)) {
            user.rename(fullName);
            outbox.add(UserUpdatedEvent.TYPE, user.getId(),
                    new UserUpdatedEvent(user.getId(), user.getEmail(), user.getFullName()));
        }
        return user;
    }

    // The unique index decides, so two simultaneous registrations cannot both succeed
    private User saveNew(User user) {
        try {
            return users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof ConstraintViolationException cause
                    && UNIQUE_EMAIL.equals(cause.getConstraintName())) {
                throw new EmailAlreadyRegisteredException();
            }
            throw e;
        }
    }
}
