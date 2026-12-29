package com.saurabh.ridebooking.services;

import com.saurabh.ridebooking.configs.JwtService;
import com.saurabh.ridebooking.dto.LoginResponseDto;
import com.saurabh.ridebooking.entities.LoginSession;
import com.saurabh.ridebooking.entities.User;
import com.saurabh.ridebooking.exceptions.LoginExpiredException;
import com.saurabh.ridebooking.repository.LoginSessionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/**
 * Keeps track of who is logged in. A refresh token is the session's id and a
 * secret, and each one is exchanged for a new one when it is used.
 */
@Service
public class LoginSessionService {

    /** Published when a session ends, so that its live updates stop too. */
    public record SessionEnded(UUID sessionId) {
    }

    private final LoginSessionRepository loginSessionRepository;
    private final JwtService jwtService;
    private final ApplicationEventPublisher eventPublisher;
    private final Duration refreshExpiration;
    private final SecureRandom random = new SecureRandom();

    public LoginSessionService(
            LoginSessionRepository loginSessionRepository,
            JwtService jwtService,
            ApplicationEventPublisher eventPublisher,
            @Value("${jwt.refresh-expiration}") Duration refreshExpiration
    ) {
        this.loginSessionRepository = loginSessionRepository;
        this.jwtService = jwtService;
        this.eventPublisher = eventPublisher;
        this.refreshExpiration = refreshExpiration;
    }

    @Transactional
    public LoginResponseDto start(User user) {

        loginSessionRepository.deleteByUserAndExpiresAtBefore(user, Instant.now());

        LoginSession session = new LoginSession();
        session.setUser(user);

        return issueTokens(session);
    }

    // Ending the session has to be saved even though the caller gets an error.
    @Transactional(noRollbackFor = LoginExpiredException.class)
    public LoginResponseDto refresh(String refreshToken) {

        LoginSession session = findSession(refreshToken)
                .orElseThrow(LoginExpiredException::new);
        String hash = hash(refreshToken);

        // An older token than the last two means that somebody has a copy, and
        // there is no telling who. Both have to log in again.
        if (!matches(session, hash) || session.getExpiresAt().isBefore(Instant.now())) {
            end(session);
            throw new LoginExpiredException();
        }

        session.setPreviousRefreshTokenHash(hash);

        return issueTokens(session);
    }

    /** Does nothing if the session has already ended. */
    @Transactional
    public void logout(String refreshToken) {

        findSession(refreshToken)
                .filter(session -> matches(session, hash(refreshToken)))
                .ifPresent(this::end);
    }

    public boolean isActive(UUID sessionId) {

        return loginSessionRepository.existsById(sessionId);
    }

    private LoginResponseDto issueTokens(LoginSession session) {

        byte[] secret = new byte[32];
        random.nextBytes(secret);
        String encodedSecret =
                Base64.getUrlEncoder().withoutPadding().encodeToString(secret);

        session.setRefreshTokenHash(hash(encodedSecret));
        session.setExpiresAt(Instant.now().plus(refreshExpiration));
        LoginSession saved = loginSessionRepository.save(session);

        return new LoginResponseDto(
                jwtService.generateAccessToken(
                        saved.getUser().getEmail(),
                        saved.getId()
                ),
                saved.getId() + "." + encodedSecret
        );
    }

    private void end(LoginSession session) {

        loginSessionRepository.delete(session);
        eventPublisher.publishEvent(new SessionEnded(session.getId()));
    }

    private Optional<LoginSession> findSession(String refreshToken) {

        try {
            return loginSessionRepository.findByIdForUpdate(
                    UUID.fromString(refreshToken.split("\\.", 2)[0])
            );
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }

    private static boolean matches(LoginSession session, String hash) {

        return hash.equals(session.getRefreshTokenHash())
                || hash.equals(session.getPreviousRefreshTokenHash());
    }

    /** The secret is long and random, so it needs no slow password hash. */
    private static String hash(String refreshToken) {

        String secret = refreshToken.substring(refreshToken.indexOf('.') + 1);

        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256")
                            .digest(secret.getBytes(StandardCharsets.UTF_8))
            );
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
