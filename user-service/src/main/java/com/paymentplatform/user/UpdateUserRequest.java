package com.paymentplatform.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(@NotBlank @Size(max = 200) String fullName) {

    public UpdateUserRequest {
        fullName = fullName == null ? null : fullName.strip();
    }
}
