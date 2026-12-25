package com.paymentplatform.events;

import java.util.UUID;

public record UserRegisteredEvent(UUID userId, String email, String fullName) {

    public static final String TYPE = "user.registered";
}
