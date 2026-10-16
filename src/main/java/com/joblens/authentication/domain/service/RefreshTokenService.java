package com.joblens.authentication.domain.service;

import com.joblens.authentication.domain.entity.RefreshToken;
import com.joblens.authentication.domain.entity.User;
import com.joblens.authentication.domain.exception.RefreshTokenExpiredException;
import com.joblens.authentication.domain.exception.RefreshTokenNotFoundException;
import com.joblens.authentication.domain.exception.RefreshTokenRevokedException;
import com.joblens.authentication.domain.repository.RefreshTokenRepository;
import com.joblens.authentication.infrastructure.security.RefreshTokenProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenRepository refreshTokenRepository;
    private final RefreshTokenProperties properties;
    private final Clock clock;

    public record RotatedToken(User user, String rawToken) {
    }

    @Transactional
    public String create(User user) {
        String rawToken = generateRawToken();
        refreshTokenRepository.save(new RefreshToken(
                user, sha256(rawToken), Instant.now(clock).plus(properties.refreshTokenTtl())));
        return rawToken;
    }

    /**
     * Validates, revokes the used token, and issues a new one for the same user.
     */
    @Transactional(noRollbackFor = RefreshTokenRevokedException.class)
    public RotatedToken rotate(String rawToken) {
        RefreshToken token = refreshTokenRepository.findByRefreshTokenHash(sha256(rawToken))
                .orElseThrow(RefreshTokenNotFoundException::new);
        Instant now = Instant.now(clock);

        if (token.isRevoked()) {
            int revoked = refreshTokenRepository.revokeAllByUserId(token.getUser().getId(), now);
            log.warn("Refresh token reuse detected for user {}, {} active sessions revoked",
                    token.getUser().getPublicId(), revoked);
            throw new RefreshTokenRevokedException();
        }
        if (token.isExpired(now)) {
            throw new RefreshTokenExpiredException();
        }

        token.revoke();
        User user = token.getUser();
        return new RotatedToken(user, create(user));
    }

    /**
     * Idempotent: if the token does not exist or has already been revoked, does nothing.
     */
    @Transactional
    public void revoke(String rawToken) {
        refreshTokenRepository.findByRefreshTokenHash(sha256(rawToken))
                .ifPresent(RefreshToken::revoke);
    }

    @Transactional
    public void revokeAllForUser(Long userId) {
        refreshTokenRepository.revokeAllByUserId(userId, Instant.now(clock));
    }

    @Transactional
    public void deleteAllForUser(Long userId) {
        refreshTokenRepository.deleteAllByUserId(userId);
    }

    private static String generateRawToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest); // 64 characters hex
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
