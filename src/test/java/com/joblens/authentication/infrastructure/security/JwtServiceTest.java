package com.joblens.authentication.infrastructure.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private static final String SECRET = "test-secret-key-with-at-least-32-bytes-for-hs256";
    private static final String OTHER_SECRET = "another-test-secret-key-with-at-least-32-bytes";
    private static final String ISSUER = "joblens-test";
    private static final Duration TTL = Duration.ofMinutes(15);

    private final JwtService jwtService = new JwtService(new JwtProperties(SECRET, ISSUER, TTL));

    @Test
    void extractUserPublicId_tokenGeneratedForPublicId_returnsSamePublicId() {
        UUID publicId = UUID.randomUUID();
        String token = jwtService.generateAccessToken(publicId);

        assertThat(jwtService.extractUserPublicId(token)).contains(publicId);
    }

    @Test
    void extractUserPublicId_expiredToken_returnsEmpty() {
        JwtService expiredTokenService = new JwtService(new JwtProperties(SECRET, ISSUER, Duration.ofMinutes(-1)));
        String token = expiredTokenService.generateAccessToken(UUID.randomUUID());

        assertThat(jwtService.extractUserPublicId(token)).isEmpty();
    }

    @Test
    void extractUserPublicId_tamperedSignature_returnsEmpty() {
        String[] parts = jwtService.generateAccessToken(UUID.randomUUID()).split("\\.");
        char replacement = parts[2].charAt(0) == 'A' ? 'B' : 'A';
        String token = parts[0] + "." + parts[1] + "." + replacement + parts[2].substring(1);

        assertThat(jwtService.extractUserPublicId(token)).isEmpty();
    }

    @Test
    void extractUserPublicId_payloadFromAnotherToken_returnsEmpty() {
        String[] original = jwtService.generateAccessToken(UUID.randomUUID()).split("\\.");
        String[] other = jwtService.generateAccessToken(UUID.randomUUID()).split("\\.");
        String token = original[0] + "." + other[1] + "." + original[2];

        assertThat(jwtService.extractUserPublicId(token)).isEmpty();
    }

    @Test
    void extractUserPublicId_tokenSignedWithOtherKey_returnsEmpty() {
        JwtService otherKeyService = new JwtService(new JwtProperties(OTHER_SECRET, ISSUER, TTL));
        String token = otherKeyService.generateAccessToken(UUID.randomUUID());

        assertThat(jwtService.extractUserPublicId(token)).isEmpty();
    }

    @Test
    void extractUserPublicId_wrongIssuer_returnsEmpty() {
        JwtService otherIssuerService = new JwtService(new JwtProperties(SECRET, "other-issuer", TTL));
        String token = otherIssuerService.generateAccessToken(UUID.randomUUID());

        assertThat(jwtService.extractUserPublicId(token)).isEmpty();
    }

    @Test
    void extractUserPublicId_subjectIsNotUuid_returnsEmpty() {
        String token = Jwts.builder()
                .issuer(ISSUER)
                .subject("not-a-uuid")
                .expiration(Date.from(Instant.now().plus(TTL)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        assertThat(jwtService.extractUserPublicId(token)).isEmpty();
    }

    @Test
    void extractUserPublicId_garbageString_returnsEmpty() {
        assertThat(jwtService.extractUserPublicId("this-is-not-a-jwt")).isEmpty();
    }

    @Test
    void extractUserPublicId_emptyString_returnsEmpty() {
        assertThat(jwtService.extractUserPublicId("")).isEmpty();
    }

    @Test
    void accessTokenTtlSeconds_configuredTtl_returnsTtlInSeconds() {
        assertThat(jwtService.accessTokenTtlSeconds()).isEqualTo(900L);
    }
}
