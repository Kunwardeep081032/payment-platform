package com.paymentplatform.user;

import com.paymentplatform.common.messaging.Outbox;
import com.paymentplatform.events.UserRegisteredEvent;
import com.paymentplatform.events.UserUpdatedEvent;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class UserService {

    private static final String UNIQUE_EMAIL = "uq_users_email";

    private final UserRepository users;
    private final Outbox outbox;

    public UserService(UserRepository users, Outbox outbox) {
        this.users = users;
        this.outbox = outbox;
    }

    @Transactional
    public User register(String email, String fullName) {
        User user = saveNew(new User(email, fullName));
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
