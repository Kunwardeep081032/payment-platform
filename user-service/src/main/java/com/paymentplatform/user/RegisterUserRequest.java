package com.paymentplatform.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Locale;

public record RegisterUserRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Size(max = 200) String fullName,
        // BCrypt only uses the first 72 bytes, so longer passwords would silently be cut
        @NotBlank @Size(min = 8, max = 72) String password) {

    /**
     * Normalizes the email and name; the password is kept exactly as typed.
     * Lower-casing the email makes A@x.com and a@x.com the same account.
     */
    public RegisterUserRequest {
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        fullName = fullName == null ? null : fullName.strip();
    }
}
