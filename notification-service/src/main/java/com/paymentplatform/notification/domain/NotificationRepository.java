package com.paymentplatform.notification.domain;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/** Repository pattern: the rest of the service reads and writes notifications only through this interface. */
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    /**
     * Returns a user's most recent notifications, newest first, up to the limit.
     * Served by the (user_id, created_at DESC) index.
     */
    List<Notification> findByUserIdOrderByCreatedAtDesc(UUID userId, Limit limit);
}
