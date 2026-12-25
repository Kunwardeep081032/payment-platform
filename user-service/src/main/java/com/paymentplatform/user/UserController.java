package com.paymentplatform.user;

import com.paymentplatform.common.web.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.UUID;

/** Registration is public; reading and updating a user is only allowed to that user. */
@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;
    private final CurrentUser currentUser;

    /**
     * Receives the user service and the current-user helper used for ownership checks.
     * The controller holds no business rules itself.
     */
    public UserController(UserService userService, CurrentUser currentUser) {
        this.userService = userService;
        this.currentUser = currentUser;
    }

    /**
     * Registers a new user; open to everyone, since a new user has no token yet.
     * After registering, the user logs in with POST /api/auth/login.
     */
    @PostMapping
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterUserRequest request) {
        User user = userService.register(request.email(), request.fullName(), request.password());
        return ResponseEntity.created(URI.create("/api/users/" + user.getId())).body(UserResponse.from(user));
    }

    /**
     * Returns a user's profile.
     * Only that user may read it; anyone else gets 403.
     */
    @GetMapping("/{id}")
    public UserResponse get(@PathVariable UUID id) {
        currentUser.requireSelf(id);
        return UserResponse.from(userService.get(id));
    }

    /**
     * Changes a user's name.
     * Only that user may change it; anyone else gets 403.
     */
    @PatchMapping("/{id}")
    public UserResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request) {
        currentUser.requireSelf(id);
        return UserResponse.from(userService.rename(id, request.fullName()));
    }
}
