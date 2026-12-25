package com.paymentplatform.events;

import java.util.UUID;

public record UserUpdatedEvent(UUID userId, String email, String fullName) {

    public static final String TYPE = "user.updated";
}
