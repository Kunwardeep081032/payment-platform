package com.paymentplatform.notification.service;

import java.util.UUID;

/**
 * What to tell one user, independent of channel. NotificationService turns it into one notification per channel
 * on which the user can be reached.
 */
public record NotificationMessage(UUID userId, String subject, String body) {
}
