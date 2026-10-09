package com.joblens.authentication.domain.service;

import com.joblens.authentication.domain.entity.RefreshToken;
import com.joblens.authentication.domain.entity.User;
import com.joblens.authentication.domain.exception.RefreshTokenExpiredException;
import com.joblens.authentication.domain.exception.RefreshTokenNotFoundException;
import com.joblens.authentication.domain.exception.RefreshTokenRevokedException;
import com.joblens.authentication.domain.repository.RefreshTokenRepository;
import com.joblens.authentication.infrastructure.security.RefreshTokenProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    private static final Duration TTL = Duration.ofDays(7);
    private static final String RAW_TOKEN = "raw-refresh-token";
    private static final long USER_ID = 42L;
    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    private RefreshTokenService service;
    private User user;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(refreshTokenRepository, new RefreshTokenProperties(TTL),
                Clock.fixed(NOW, ZoneOffset.UTC));
        user = new User("user@example.com", "hash");
        ReflectionTestUtils.setField(user, "id", USER_ID);
    }

    @Test
    void create_validUser_storesSha256HashInsteadOfRawToken() {
        String rawToken = service.create(user);

        assertThat(captureSavedToken().getRefreshTokenHash())
                .hasSize(64)
                .isEqualTo(sha256(rawToken))
                .isNotEqualTo(rawToken);
    }

    @Test
    void create_validUser_setsExpirationFromConfiguredTtl() {
        service.create(user);

        assertThat(captureSavedToken().getExpirationDate()).isEqualTo(NOW.plus(TTL));
    }

    @Test
    void create_validUser_associatesTokenWithUser() {
        service.create(user);

        assertThat(captureSavedToken().getUser()).isSameAs(user);
    }

    @Test
    void create_calledTwice_returnsDifferentTokens() {
        assertThat(service.create(user)).isNotEqualTo(service.create(user));
    }

    @Test
    void rotate_validToken_revokesOldToken() {
        RefreshToken token = activeToken();
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.of(token));

        service.rotate(RAW_TOKEN);

        assertThat(token.isRevoked()).isTrue();
    }

    @Test
    void rotate_validToken_returnsNewTokenForSameUser() {
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.of(activeToken()));

        RefreshTokenService.RotatedToken rotated = service.rotate(RAW_TOKEN);

        assertThat(rotated.user()).isSameAs(user);
        assertThat(rotated.rawToken()).isNotEqualTo(RAW_TOKEN);
    }

    @Test
    void rotate_validToken_savesHashOfNewTokenForSameUser() {
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.of(activeToken()));

        RefreshTokenService.RotatedToken rotated = service.rotate(RAW_TOKEN);

        RefreshToken saved = captureSavedToken();
        assertThat(saved.getRefreshTokenHash()).isEqualTo(sha256(rotated.rawToken()));
        assertThat(saved.getUser()).isSameAs(user);
    }

    @Test
    void rotate_validToken_doesNotRevokeOtherSessions() {
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.of(activeToken()));

        service.rotate(RAW_TOKEN);

        verify(refreshTokenRepository, never()).revokeAllByUserId(anyLong(), any());
    }

    @Test
    void rotate_unknownToken_throwsRefreshTokenNotFoundException() {
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotate(RAW_TOKEN)).isInstanceOf(RefreshTokenNotFoundException.class);
    }

    @Test
    void rotate_expiredToken_throwsRefreshTokenExpiredException() {
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.of(expiredToken()));

        assertThatThrownBy(() -> service.rotate(RAW_TOKEN)).isInstanceOf(RefreshTokenExpiredException.class);
    }

    @Test
    void rotate_tokenExpiringExactlyNow_throwsRefreshTokenExpiredException() {
        RefreshToken token = new RefreshToken(user, sha256(RAW_TOKEN), NOW);
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> service.rotate(RAW_TOKEN)).isInstanceOf(RefreshTokenExpiredException.class);
    }

    @Test
    void rotate_tokenExpiringOneMillisecondAfterNow_issuesNewToken() {
        RefreshToken token = new RefreshToken(user, sha256(RAW_TOKEN), NOW.plusMillis(1));
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.of(token));

        assertThat(service.rotate(RAW_TOKEN).user()).isSameAs(user);
    }

    @Test
    void rotate_expiredToken_doesNotIssueNewToken() {
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.of(expiredToken()));

        assertThatThrownBy(() -> service.rotate(RAW_TOKEN)).isInstanceOf(RefreshTokenExpiredException.class);
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void rotate_revokedToken_throwsRefreshTokenRevokedException() {
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.of(revokedToken()));

        assertThatThrownBy(() -> service.rotate(RAW_TOKEN)).isInstanceOf(RefreshTokenRevokedException.class);
    }

    @Test
    void rotate_revokedToken_revokesAllUserSessions() {
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.of(revokedToken()));

        assertThatThrownBy(() -> service.rotate(RAW_TOKEN)).isInstanceOf(RefreshTokenRevokedException.class);
        verify(refreshTokenRepository).revokeAllByUserId(USER_ID, NOW);
    }

    @Test
    void rotate_revokedToken_doesNotIssueNewToken() {
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.of(revokedToken()));

        assertThatThrownBy(() -> service.rotate(RAW_TOKEN)).isInstanceOf(RefreshTokenRevokedException.class);
        verify(refreshTokenRepository, never()).save(any());
    }

    @Test
    void revoke_activeToken_marksTokenRevoked() {
        RefreshToken token = activeToken();
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.of(token));

        service.revoke(RAW_TOKEN);

        assertThat(token.isRevoked()).isTrue();
    }

    @Test
    void revoke_unknownToken_doesNotThrow() {
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.empty());

        assertThatCode(() -> service.revoke(RAW_TOKEN)).doesNotThrowAnyException();
    }

    @Test
    void revoke_alreadyRevokedToken_keepsTokenRevokedWithoutThrowing() {
        RefreshToken token = revokedToken();
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.of(token));

        assertThatCode(() -> service.revoke(RAW_TOKEN)).doesNotThrowAnyException();
        assertThat(token.isRevoked()).isTrue();
    }

    @Test
    void revoke_alreadyRevokedToken_doesNotRevokeOtherSessions() {
        when(refreshTokenRepository.findByRefreshTokenHash(sha256(RAW_TOKEN))).thenReturn(Optional.of(revokedToken()));

        service.revoke(RAW_TOKEN);

        verify(refreshTokenRepository, never()).revokeAllByUserId(anyLong(), any());
    }

    @Test
    void revokeAllForUser_userId_revokesAllTokensOfThatUserAtCurrentInstant() {
        service.revokeAllForUser(USER_ID);

        verify(refreshTokenRepository).revokeAllByUserId(USER_ID, NOW);
    }

    private RefreshToken activeToken() {
        return new RefreshToken(user, sha256(RAW_TOKEN), NOW.plus(Duration.ofDays(1)));
    }

    private RefreshToken expiredToken() {
        return new RefreshToken(user, sha256(RAW_TOKEN), NOW.minus(Duration.ofMinutes(1)));
    }

    private RefreshToken revokedToken() {
        RefreshToken token = activeToken();
        token.revoke();
        return token;
    }

    private RefreshToken captureSavedToken() {
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(captor.capture());
        return captor.getValue();
    }

    private static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
