package com.joblens.authentication.infrastructure.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class JwtServiceTest {

    private static final String SECRET = "test-secret-key-with-at-least-32-bytes-for-hs256";
    private static final String OTHER_SECRET = "another-test-secret-key-with-at-least-32-bytes";
    private static final String ISSUER = "joblens-test";
    private static final Duration TTL = Duration.ofMinutes(15);
    // Whole seconds on purpose: JWT iat/exp are NumericDate (seconds), so milliseconds would be lost.
    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private final JwtService jwtService = new JwtService(new JwtProperties(SECRET, ISSUER, TTL), CLOCK);

    @Test
    void extractUserPublicId_tokenGeneratedForPublicId_returnsSamePublicId() {
        UUID publicId = UUID.randomUUID();
        String token = jwtService.generateAccessToken(publicId);

        assertThat(jwtService.extractUserPublicId(token)).contains(publicId);
    }

    @Test
    void extractUserPublicId_oneSecondBeforeExpiration_returnsPublicId() {
        UUID publicId = UUID.randomUUID();
        String token = jwtService.generateAccessToken(publicId);

        assertThat(serviceAt(NOW.plus(TTL).minusSeconds(1)).extractUserPublicId(token)).contains(publicId);
    }

    // jjwt only rejects when now > exp (no clock skew configured); unlike RefreshToken, which is expired at now == exp.
    @Test
    void extractUserPublicId_exactlyAtExpiration_returnsPublicId() {
        UUID publicId = UUID.randomUUID();
        String token = jwtService.generateAccessToken(publicId);

        assertThat(serviceAt(NOW.plus(TTL)).extractUserPublicId(token)).contains(publicId);
    }

    @Test
    void extractUserPublicId_oneSecondAfterExpiration_returnsEmpty() {
        String token = jwtService.generateAccessToken(UUID.randomUUID());

        assertThat(serviceAt(NOW.plus(TTL).plusSeconds(1)).extractUserPublicId(token)).isEmpty();
    }

    @Test
    void generateAccessToken_fixedClock_setsIssuedAtAndExpirationFromClock() {
        Claims claims = Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .clock(() -> Date.from(NOW))
                .build()
                .parseSignedClaims(jwtService.generateAccessToken(UUID.randomUUID()))
                .getPayload();

        assertThat(claims.getIssuedAt()).isEqualTo(Date.from(NOW));
        assertThat(claims.getExpiration()).isEqualTo(Date.from(NOW.plus(TTL)));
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
        JwtService otherKeyService = new JwtService(new JwtProperties(OTHER_SECRET, ISSUER, TTL), CLOCK);
        String token = otherKeyService.generateAccessToken(UUID.randomUUID());

        assertThat(jwtService.extractUserPublicId(token)).isEmpty();
    }

    @Test
    void extractUserPublicId_wrongIssuer_returnsEmpty() {
        JwtService otherIssuerService = new JwtService(new JwtProperties(SECRET, "other-issuer", TTL), CLOCK);
        String token = otherIssuerService.generateAccessToken(UUID.randomUUID());

        assertThat(jwtService.extractUserPublicId(token)).isEmpty();
    }

    @Test
    void extractUserPublicId_subjectIsNotUuid_returnsEmpty() {
        String token = Jwts.builder()
                .issuer(ISSUER)
                .subject("not-a-uuid")
                .expiration(Date.from(NOW.plus(TTL)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        assertThat(jwtService.extractUserPublicId(token)).isEmpty();
    }

    @Test
    void extractUserPublicId_noSubject_returnsEmpty() {
        String token = Jwts.builder()
                .issuer(ISSUER)
                .expiration(Date.from(NOW.plus(TTL)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        assertThat(jwtService.extractUserPublicId(token)).isEmpty();
    }

    @Test
    void extractUserPublicId_noExpiration_returnsEmpty() {
        String token = Jwts.builder()
                .issuer(ISSUER)
                .subject(UUID.randomUUID().toString())
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        assertThat(jwtService.extractUserPublicId(token)).isEmpty();
    }

    @Test
    void extractUserPublicId_algNone_returnsEmpty() {
        String token = Jwts.builder()
                .issuer(ISSUER)
                .subject(UUID.randomUUID().toString())
                .expiration(Date.from(NOW.plus(TTL)))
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

    private static JwtService serviceAt(Instant instant) {
        return new JwtService(new JwtProperties(SECRET, ISSUER, TTL), Clock.fixed(instant, ZoneOffset.UTC));
    }
}
