package com.joblens.authentication.domain.entity;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class RefreshTokenTest {

    private static final Instant NOW = Instant.parse("2026-01-01T12:00:00Z");
    private static final String HASH = "a".repeat(64);

    private final User user = new User("user@example.com", "hash");

    @Test
    void constructor_newToken_isNotRevoked() {
        RefreshToken token = new RefreshToken(user, HASH, NOW.plus(Duration.ofDays(1)));

        assertThat(token.isRevoked()).isFalse();
    }

    @Test
    void revoke_activeToken_marksTokenRevoked() {
        RefreshToken token = new RefreshToken(user, HASH, NOW.plus(Duration.ofDays(1)));

        token.revoke();

        assertThat(token.isRevoked()).isTrue();
    }

    @Test
    void revoke_alreadyRevokedToken_staysRevoked() {
        RefreshToken token = new RefreshToken(user, HASH, NOW.plus(Duration.ofDays(1)));
        token.revoke();

        token.revoke();

        assertThat(token.isRevoked()).isTrue();
    }

    @Test
    void isExpired_expirationInThePast_returnsTrue() {
        RefreshToken token = new RefreshToken(user, HASH, NOW.minusSeconds(1));

        assertThat(token.isExpired(NOW)).isTrue();
    }

    @Test
    void isExpired_expirationEqualToNow_returnsTrue() {
        RefreshToken token = new RefreshToken(user, HASH, NOW);

        assertThat(token.isExpired(NOW)).isTrue();
    }

    @Test
    void isExpired_expirationInTheFuture_returnsFalse() {
        RefreshToken token = new RefreshToken(user, HASH, NOW.plusSeconds(1));

        assertThat(token.isExpired(NOW)).isFalse();
    }
}
