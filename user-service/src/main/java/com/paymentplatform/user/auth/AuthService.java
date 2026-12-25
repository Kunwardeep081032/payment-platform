package com.paymentplatform.user.auth;

import com.paymentplatform.user.User;
import com.paymentplatform.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Application service (facade) for login: checks passwords and hands out token pairs.
 * Signing is delegated to AccessTokenIssuer and refresh-token bookkeeping to RefreshTokens.
 */
@Service
public class AuthService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenIssuer accessTokens;
    private final RefreshTokens refreshTokens;
    private final AuthProperties properties;
    private final String dummyHash;

    /**
     * Receives its collaborators, and prepares a hash to check against when the email is unknown.
     * Checking a password always costs the same, so response times do not reveal which emails exist.
     */
    AuthService(UserRepository users, PasswordEncoder passwordEncoder, AccessTokenIssuer accessTokens,
                RefreshTokens refreshTokens, AuthProperties properties) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.accessTokens = accessTokens;
        this.refreshTokens = refreshTokens;
        this.properties = properties;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /**
     * Checks the email and password and starts a new login session.
     * Unknown email, wrong password and inactive account all give the same 401 answer.
     */
    @Transactional
    public TokenResponse login(String email, String password) {
        User user = users.findByEmail(email).orElse(null);
        String hash = user != null && user.getPasswordHash() != null ? user.getPasswordHash() : dummyHash;
        boolean passwordMatches = passwordEncoder.matches(password, hash);
        if (user == null || !passwordMatches || !user.canLogIn()) {
            throw new InvalidCredentialsException();
        }
        return tokens(user, UUID.randomUUID(), now());
    }

    /**
     * Swaps a refresh token for a new pair in the same login session.
     * Refused if the account was suspended or closed since the login.
     */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public TokenResponse refresh(String refreshToken) {
        Instant now = now();
        RefreshToken used = refreshTokens.consume(refreshToken, now);
        User user = users.findById(used.getUserId())
                .filter(User::canLogIn)
                .orElseThrow(InvalidRefreshTokenException::new);
        return tokens(user, used.getFamilyId(), now);
    }

    /**
     * Ends the login session the refresh token belongs to.
     * Access tokens already handed out keep working until they expire, at most access-token-ttl.
     */
    @Transactional
    public void logout(String refreshToken) {
        refreshTokens.revokeSession(refreshToken, now());
    }

    /**
     * Builds the response: a new access token and a new refresh token in the given session.
     * Lifetimes are given in seconds, as OAuth clients expect.
     */
    private TokenResponse tokens(User user, UUID familyId, Instant now) {
        AccessTokenIssuer.AccessToken access = accessTokens.issue(user, now);
        String refresh = refreshTokens.issue(user.getId(), familyId, now);
        return new TokenResponse(access.value(), "Bearer", properties.accessTokenTtl().toSeconds(), refresh,
                properties.refreshTokenTtl().toSeconds());
    }

    /**
     * Returns the current time at the precision PostgreSQL stores.
     * Token times then compare correctly after a round trip through the database.
     */
    private static Instant now() {
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
