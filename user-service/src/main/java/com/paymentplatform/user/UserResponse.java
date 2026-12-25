package com.paymentplatform.user;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(
        UUID id, String email, String fullName, UserStatus status, Instant createdAt, Instant updatedAt) {

    static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getFullName(), user.getStatus(),
                user.getCreatedAt(), user.getUpdatedAt());
    }
}
