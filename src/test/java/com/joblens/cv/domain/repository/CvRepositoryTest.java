package com.joblens.cv.domain.repository;

import com.joblens.cv.domain.entity.Cv;
import com.joblens.support.PostgresTestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(PostgresTestcontainersConfig.class)
@ActiveProfiles("test")
class CvRepositoryTest {

    private static final String FILE_NAME = "cv.pdf";
    private static final String CONTENT = "Jane Doe";

    @Autowired
    private CvRepository cvRepository;

    @Autowired
    private TestEntityManager entityManager;

    // mapping

    @Test
    void save_newCv_persistsAllColumns() {
        Long owner = persistUser("owner@example.com");
        Cv saved = cvRepository.saveAndFlush(new Cv(owner, FILE_NAME, CONTENT, "a.pdf"));
        entityManager.clear();

        Cv found = cvRepository.findById(saved.getId()).orElseThrow();

        assertThat(found.getPublicId()).isEqualTo(saved.getPublicId());
        assertThat(found.getFileName()).isEqualTo(FILE_NAME);
        assertThat(found.getContent()).isEqualTo(CONTENT);
        assertThat(found.getStorageKey()).isEqualTo("a.pdf");
        assertThat(found.getUserId()).isEqualTo(owner);
        assertThat(found.getCreatedAt()).isCloseTo(saved.getCreatedAt(), within(1, ChronoUnit.MILLIS));
    }

    @Test
    void saveAndFlush_duplicateStorageKey_throwsDataIntegrityViolationException() {
        Long owner = persistUser("owner@example.com");
        cvRepository.saveAndFlush(new Cv(owner, FILE_NAME, CONTENT, "a.pdf"));

        assertThatThrownBy(() -> cvRepository.saveAndFlush(new Cv(owner, "other.pdf", CONTENT, "a.pdf")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // countByUserId

    @Test
    void countByUserId_cvsOfSeveralUsers_countsOnlyThatUsersCvs() {
        Long owner = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
        persistCv(owner, "a.pdf");
        persistCv(owner, "b.pdf");
        persistCv(other, "c.pdf");

        assertThat(cvRepository.countByUserId(owner)).isEqualTo(2);
    }

    // findByUserIdOrderByCreatedAtDesc

    @Test
    void findByUserIdOrderByCreatedAtDesc_cvsOfSeveralUsers_returnsOnlyThatUsersCvsNewestFirst() {
        Long owner = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
        Cv middle = persistCv(owner, "middle.pdf");
        Cv newest = persistCv(owner, "newest.pdf");
        Cv oldest = persistCv(owner, "oldest.pdf");
        Cv othersNewest = persistCv(other, "other.pdf");
        // Fixed timestamps, inserted out of order, so the result depends only on ORDER BY.
        setCreatedAt(middle, Instant.parse("2026-01-02T00:00:00Z"));
        setCreatedAt(newest, Instant.parse("2026-01-03T00:00:00Z"));
        setCreatedAt(oldest, Instant.parse("2026-01-01T00:00:00Z"));
        setCreatedAt(othersNewest, Instant.parse("2026-01-04T00:00:00Z"));
        entityManager.clear();

        assertThat(cvRepository.findByUserIdOrderByCreatedAtDesc(owner))
                .extracting(Cv::getStorageKey)
                .containsExactly("newest.pdf", "middle.pdf", "oldest.pdf");
    }

    // findStorageKeysByUserId

    @Test
    void findStorageKeysByUserId_cvsOfSeveralUsers_returnsOnlyThatUsersKeys() {
        Long owner = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
        persistCv(owner, "a.pdf");
        persistCv(owner, "b.pdf");
        persistCv(other, "c.pdf");

        assertThat(cvRepository.findStorageKeysByUserId(owner)).containsExactlyInAnyOrder("a.pdf", "b.pdf");
    }

    @Test
    void findStorageKeysByUserId_userWithoutCvs_returnsEmpty() {
        Long withoutCvs = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
        persistCv(other, "a.pdf");

        assertThat(cvRepository.findStorageKeysByUserId(withoutCvs)).isEmpty();
    }

    // findByPublicIdAndUserId

    @Test
    void findByPublicIdAndUserId_owner_returnsCv() {
        Long owner = persistUser("owner@example.com");
        Cv cv = persistCv(owner, "a.pdf");
        entityManager.clear();

        assertThat(cvRepository.findByPublicIdAndUserId(cv.getPublicId(), owner))
                .get()
                .extracting(Cv::getId)
                .isEqualTo(cv.getId());
    }

    @Test
    void findByPublicIdAndUserId_otherUsersCv_returnsEmpty() {
        Long owner = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
        Cv othersCv = persistCv(other, "a.pdf");

        assertThat(cvRepository.findByPublicIdAndUserId(othersCv.getPublicId(), owner)).isEmpty();
    }

    // findIdByPublicIdAndUserId

    @Test
    void findIdByPublicIdAndUserId_owner_returnsId() {
        Long owner = persistUser("owner@example.com");
        Cv cv = persistCv(owner, "a.pdf");
        entityManager.clear();

        assertThat(cvRepository.findIdByPublicIdAndUserId(cv.getPublicId(), owner)).contains(cv.getId());
    }

    @Test
    void findIdByPublicIdAndUserId_otherUsersCv_returnsEmpty() {
        Long owner = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
        Cv othersCv = persistCv(other, "a.pdf");

        assertThat(cvRepository.findIdByPublicIdAndUserId(othersCv.getPublicId(), owner)).isEmpty();
    }

    // findPublicIdById

    @Test
    void findPublicIdById_existingCv_returnsPublicId() {
        Long owner = persistUser("owner@example.com");
        Cv cv = persistCv(owner, "a.pdf");
        entityManager.clear();

        assertThat(cvRepository.findPublicIdById(cv.getId())).contains(cv.getPublicId());
    }

    @Test
    void findPublicIdById_unknownId_returnsEmpty() {
        Long owner = persistUser("owner@example.com");
        persistCv(owner, "a.pdf");

        assertThat(cvRepository.findPublicIdById(-1L)).isEmpty();
    }

    // deleteAllByUserId

    @Test
    void deleteAllByUserId_cvsOfSeveralUsers_deletesOnlyThatUsersCvs() {
        Long owner = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
        persistCv(owner, "a.pdf");
        persistCv(owner, "b.pdf");
        persistCv(other, "c.pdf");

        cvRepository.deleteAllByUserId(owner);

        assertThat(countCvsInDatabase(owner)).isZero();
        assertThat(countCvsInDatabase(other)).isEqualTo(1);
    }

    @Test
    void deleteAllByUserId_userWithoutCvs_changesNothing() {
        Long withoutCvs = persistUser("owner@example.com");
        Long other = persistUser("other@example.com");
        persistCv(other, "a.pdf");

        assertThatCode(() -> cvRepository.deleteAllByUserId(withoutCvs)).doesNotThrowAnyException();

        assertThat(countCvsInDatabase(other)).isEqualTo(1);
    }

    // Inserted with SQL so this module's tests don't depend on the authentication module's User entity.
    private Long persistUser(String email) {
        Number id = (Number) entityManager.getEntityManager()
                .createNativeQuery("""
                        insert into user_account (public_id, email, password_hash, created_at, updated_at)
                        values (:publicId, :email, 'hashed-password', now(), now())
                        returning id""")
                .setParameter("publicId", UUID.randomUUID())
                .setParameter("email", email)
                .getSingleResult();
        return id.longValue();
    }

    private Cv persistCv(Long userId, String storageKey) {
        return entityManager.persistAndFlush(new Cv(userId, FILE_NAME, CONTENT, storageKey));
    }

    private void setCreatedAt(Cv cv, Instant createdAt) {
        entityManager.getEntityManager()
                .createNativeQuery("update cv set created_at = :createdAt where id = :id")
                .setParameter("createdAt", createdAt)
                .setParameter("id", cv.getId())
                .executeUpdate();
    }

    private long countCvsInDatabase(Long userId) {
        Number count = (Number) entityManager.getEntityManager()
                .createNativeQuery("select count(*) from cv where user_account_id = :userId")
                .setParameter("userId", userId)
                .getSingleResult();
        return count.longValue();
    }
}
