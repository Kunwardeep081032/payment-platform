package com.paymentplatform.notification.domain;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Repository pattern: the rest of the service reads and writes notifications only through this interface. */
public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    /**
     * Returns a user's most recent notifications, newest first, up to the limit.
     * Served by the (user_id, created_at DESC) index.
     */
    List<Notification> findByUserIdOrderByCreatedAtDesc(UUID userId, Limit limit);

    /**
     * Locks and returns PENDING notifications last dispatched before the given time, oldest first.
     * SKIP LOCKED lets several instances reconcile at once without ever taking the same rows.
     */
    @Query(value = """
            SELECT * FROM notifications
            WHERE status = 'PENDING' AND last_dispatched_at < :dispatchedBefore
            ORDER BY last_dispatched_at
            LIMIT :limit
            FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<Notification> lockAwaitingReport(Instant dispatchedBefore, int limit);
}
