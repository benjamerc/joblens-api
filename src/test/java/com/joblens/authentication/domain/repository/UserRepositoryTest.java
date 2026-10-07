package com.joblens.authentication.domain.repository;

import com.joblens.authentication.domain.entity.User;
import com.joblens.support.PostgresTestcontainersConfig;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestcontainersConfig.class)
@ActiveProfiles("test")
class UserRepositoryTest {

    private static final String EMAIL = "repo-user@example.com";
    private static final String PASSWORD_HASH = "hashed-password";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private Flyway flyway;

    @Test
    void schema_contextStartedWithDdlValidate_hasNoPendingMigrations() {
        assertThat(flyway.info().applied()).isNotEmpty();
        assertThat(flyway.info().pending()).isEmpty();
    }

    @Test
    void findByEmail_existingEmail_returnsUser() {
        User saved = userRepository.saveAndFlush(new User(EMAIL, PASSWORD_HASH));

        assertThat(userRepository.findByEmail(EMAIL))
                .get()
                .extracting(User::getPublicId)
                .isEqualTo(saved.getPublicId());
    }

    @Test
    void findByEmail_unknownEmail_returnsEmpty() {
        assertThat(userRepository.findByEmail("unknown@example.com")).isEmpty();
    }

    @Test
    void existsByEmail_existingEmail_returnsTrue() {
        userRepository.saveAndFlush(new User(EMAIL, PASSWORD_HASH));

        assertThat(userRepository.existsByEmail(EMAIL)).isTrue();
    }

    @Test
    void existsByEmail_unknownEmail_returnsFalse() {
        assertThat(userRepository.existsByEmail("unknown@example.com")).isFalse();
    }

    @Test
    void saveAndFlush_duplicateEmail_throwsDataIntegrityViolationException() {
        userRepository.saveAndFlush(new User(EMAIL, PASSWORD_HASH));

        assertThatThrownBy(() -> userRepository.saveAndFlush(new User(EMAIL, "other-hash")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
