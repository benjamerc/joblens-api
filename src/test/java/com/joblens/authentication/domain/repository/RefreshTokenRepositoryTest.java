package com.joblens.authentication.domain.repository;

import com.joblens.authentication.domain.entity.RefreshToken;
import com.joblens.authentication.domain.entity.User;
import com.joblens.support.PostgresTestcontainersConfig;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestcontainersConfig.class)
@ActiveProfiles("test")
class RefreshTokenRepositoryTest {

    private static final String PASSWORD_HASH = "hashed-password";
    private static final Instant EXPIRATION = Instant.now().plus(Duration.ofDays(7));

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void findByRefreshTokenHash_existingHash_loadsUserEagerly() {
        User user = persistUser("owner@example.com");
        persistToken(user, hash('a'));
        entityManager.clear();

        RefreshToken found = refreshTokenRepository.findByRefreshTokenHash(hash('a')).orElseThrow();
        entityManager.clear();

        assertThat(Hibernate.isInitialized(found.getUser())).isTrue();
        assertThat(found.getUser().getEmail()).isEqualTo("owner@example.com");
    }

    @Test
    void findByRefreshTokenHash_unknownHash_returnsEmpty() {
        assertThat(refreshTokenRepository.findByRefreshTokenHash(hash('z'))).isEmpty();
    }

    @Test
    void revokeAllByUserId_activeTokens_revokesOnlyThatUsersActiveTokens() {
        User owner = persistUser("owner@example.com");
        User other = persistUser("other@example.com");
        RefreshToken active1 = persistToken(owner, hash('a'));
        RefreshToken active2 = persistToken(owner, hash('b'));
        RefreshToken alreadyRevoked = persistToken(owner, hash('c'));
        alreadyRevoked.revoke();
        RefreshToken otherUsers = persistToken(other, hash('d'));
        entityManager.flush();

        int revoked = refreshTokenRepository.revokeAllByUserId(owner.getId(), Instant.now());

        assertThat(revoked).isEqualTo(2);
        assertThat(reload(active1).isRevoked()).isTrue();
        assertThat(reload(active2).isRevoked()).isTrue();
        assertThat(reload(otherUsers).isRevoked()).isFalse();
    }

    @Test
    void revokeAllByUserId_activeTokens_setsUpdatedAtOnlyOnRevokedTokens() {
        Instant now = Instant.now().plus(Duration.ofMinutes(1)).truncatedTo(ChronoUnit.MICROS);
        User owner = persistUser("owner@example.com");
        User other = persistUser("other@example.com");
        RefreshToken active = persistToken(owner, hash('a'));
        RefreshToken alreadyRevoked = persistToken(owner, hash('b'));
        alreadyRevoked.revoke();
        RefreshToken otherUsers = persistToken(other, hash('c'));
        entityManager.flush();
        entityManager.clear();
        Instant alreadyRevokedUpdatedAt = reload(alreadyRevoked).getUpdatedAt();
        Instant otherUsersUpdatedAt = reload(otherUsers).getUpdatedAt();

        refreshTokenRepository.revokeAllByUserId(owner.getId(), now);

        assertThat(reload(active).getUpdatedAt()).isEqualTo(now);
        assertThat(reload(alreadyRevoked).getUpdatedAt()).isEqualTo(alreadyRevokedUpdatedAt);
        assertThat(reload(otherUsers).getUpdatedAt()).isEqualTo(otherUsersUpdatedAt);
    }

    @Test
    void revokeAllByUserId_managedTokenInContext_clearsPersistenceContext() {
        User owner = persistUser("owner@example.com");
        RefreshToken token = persistToken(owner, hash('a'));
        entityManager.flush();

        refreshTokenRepository.revokeAllByUserId(owner.getId(), Instant.now());

        assertThat(entityManager.getEntityManager().contains(token)).isFalse();
        assertThat(reload(token).isRevoked()).isTrue();
    }

    @Test
    void deleteAllByUserId_userWithTokens_deletesAllThatUsersTokens() {
        User owner = persistUser("owner@example.com");
        RefreshToken active = persistToken(owner, hash('a'));
        RefreshToken revoked = persistToken(owner, hash('b'));
        revoked.revoke();
        RefreshToken expired = entityManager.persist(
                new RefreshToken(owner, hash('c'), Instant.now().minus(Duration.ofDays(1))));
        entityManager.flush();

        refreshTokenRepository.deleteAllByUserId(owner.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(countTokensInDatabase(owner)).isZero();
        assertThat(refreshTokenRepository.findById(active.getId())).isEmpty();
        assertThat(refreshTokenRepository.findById(revoked.getId())).isEmpty();
        assertThat(refreshTokenRepository.findById(expired.getId())).isEmpty();
    }

    @Test
    void deleteAllByUserId_otherUsersTokens_keepsThem() {
        User owner = persistUser("owner@example.com");
        User other = persistUser("other@example.com");
        persistToken(owner, hash('a'));
        RefreshToken otherActive = persistToken(other, hash('b'));
        RefreshToken otherRevoked = persistToken(other, hash('c'));
        otherRevoked.revoke();
        entityManager.flush();

        refreshTokenRepository.deleteAllByUserId(owner.getId());
        entityManager.flush();
        entityManager.clear();

        assertThat(countTokensInDatabase(owner)).isZero();
        assertThat(countTokensInDatabase(other)).isEqualTo(2);
        assertThat(reload(otherActive).isRevoked()).isFalse();
        assertThat(reload(otherRevoked).isRevoked()).isTrue();
    }

    @Test
    void deleteAllByUserId_userWithoutTokens_changesNothing() {
        User withoutTokens = persistUser("owner@example.com");
        User other = persistUser("other@example.com");
        persistToken(other, hash('a'));
        persistToken(other, hash('b'));
        entityManager.flush();

        assertThatCode(() -> refreshTokenRepository.deleteAllByUserId(withoutTokens.getId()))
                .doesNotThrowAnyException();
        entityManager.flush();
        entityManager.clear();

        assertThat(countTokensInDatabase(withoutTokens)).isZero();
        assertThat(countTokensInDatabase(other)).isEqualTo(2);
    }

    private User persistUser(String email) {
        return entityManager.persist(new User(email, PASSWORD_HASH));
    }

    private RefreshToken persistToken(User user, String tokenHash) {
        return entityManager.persist(new RefreshToken(user, tokenHash, EXPIRATION));
    }

    private RefreshToken reload(RefreshToken token) {
        return refreshTokenRepository.findById(token.getId()).orElseThrow();
    }

    private long countTokensInDatabase(User user) {
        Number count = (Number) entityManager.getEntityManager()
                .createNativeQuery("select count(*) from refresh_token where user_account_id = :userId")
                .setParameter("userId", user.getId())
                .getSingleResult();
        return count.longValue();
    }

    private static String hash(char c) {
        return String.valueOf(c).repeat(64);
    }
}
