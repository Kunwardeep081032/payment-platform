package com.paymentplatform.user.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Login, token refresh and logout. All open: they are how a client gets a token in the first place. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    /**
     * Receives the auth service.
     * The controller only translates HTTP to service calls and back.
     */
    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /**
     * Logs in with email and password and returns an access token and a refresh token.
     * Wrong credentials give 401 with the same message whatever was wrong.
     */
    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request.email(), request.password());
    }

    /**
     * Returns a new token pair for a valid refresh token; the old refresh token stops working.
     * Reusing an old refresh token logs out that whole session.
     */
    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest request) {
        return authService.refresh(request.refreshToken());
    }

    /**
     * Ends the session of the given refresh token.
     * Always answers 204, even for an unknown token, so it reveals nothing.
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest request) {
        authService.logout(request.refreshToken());
    }

    public record LoginRequest(@NotBlank String email, @NotBlank String password) {
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
    }
}
