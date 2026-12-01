package com.joblens.cv.domain.repository;

import com.joblens.cv.api.CvReference;
import com.joblens.cv.domain.entity.Cv;
import com.joblens.support.JpaSliceTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static com.joblens.support.SqlFixtures.countWhere;
import static com.joblens.support.SqlFixtures.persistUser;
import static com.joblens.support.SqlFixtures.setCreatedAt;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

@JpaSliceTest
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
        Long owner = persistUser(entityManager, "owner@example.com");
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
        Long owner = persistUser(entityManager, "owner@example.com");
        cvRepository.saveAndFlush(new Cv(owner, FILE_NAME, CONTENT, "a.pdf"));

        assertThatThrownBy(() -> cvRepository.saveAndFlush(new Cv(owner, "other.pdf", CONTENT, "a.pdf")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    // countByUserId

    @Test
    void countByUserId_cvsOfSeveralUsers_countsOnlyThatUsersCvs() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        persistCv(owner, "a.pdf");
        persistCv(owner, "b.pdf");
        persistCv(other, "c.pdf");

        assertThat(cvRepository.countByUserId(owner)).isEqualTo(2);
    }

    // findByUserIdOrderByCreatedAtDesc

    @Test
    void findByUserIdOrderByCreatedAtDesc_cvsOfSeveralUsers_returnsOnlyThatUsersCvsNewestFirst() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        Cv middle = persistCv(owner, "middle.pdf");
        Cv newest = persistCv(owner, "newest.pdf");
        Cv oldest = persistCv(owner, "oldest.pdf");
        Cv othersNewest = persistCv(other, "other.pdf");
        // Fixed timestamps, inserted out of order, so the result depends only on ORDER BY.
        setCreatedAt(entityManager, "cv", middle.getId(), Instant.parse("2026-01-02T00:00:00Z"));
        setCreatedAt(entityManager, "cv", newest.getId(), Instant.parse("2026-01-03T00:00:00Z"));
        setCreatedAt(entityManager, "cv", oldest.getId(), Instant.parse("2026-01-01T00:00:00Z"));
        setCreatedAt(entityManager, "cv", othersNewest.getId(), Instant.parse("2026-01-04T00:00:00Z"));
        entityManager.clear();

        assertThat(cvRepository.findByUserIdOrderByCreatedAtDesc(owner))
                .extracting(Cv::getStorageKey)
                .containsExactly("newest.pdf", "middle.pdf", "oldest.pdf");
    }

    // findStorageKeysByUserId

    @Test
    void findStorageKeysByUserId_cvsOfSeveralUsers_returnsOnlyThatUsersKeys() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        persistCv(owner, "a.pdf");
        persistCv(owner, "b.pdf");
        persistCv(other, "c.pdf");

        assertThat(cvRepository.findStorageKeysByUserId(owner)).containsExactlyInAnyOrder("a.pdf", "b.pdf");
    }

    @Test
    void findStorageKeysByUserId_userWithoutCvs_returnsEmpty() {
        Long withoutCvs = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        persistCv(other, "a.pdf");

        assertThat(cvRepository.findStorageKeysByUserId(withoutCvs)).isEmpty();
    }

    // findByPublicIdAndUserId

    @Test
    void findByPublicIdAndUserId_owner_returnsCv() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Cv cv = persistCv(owner, "a.pdf");
        entityManager.clear();

        assertThat(cvRepository.findByPublicIdAndUserId(cv.getPublicId(), owner))
                .get()
                .extracting(Cv::getId)
                .isEqualTo(cv.getId());
    }

    @Test
    void findByPublicIdAndUserId_otherUsersCv_returnsEmpty() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        Cv othersCv = persistCv(other, "a.pdf");

        assertThat(cvRepository.findByPublicIdAndUserId(othersCv.getPublicId(), owner)).isEmpty();
    }

    // findIdByPublicIdAndUserId

    @Test
    void findIdByPublicIdAndUserId_owner_returnsId() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Cv cv = persistCv(owner, "a.pdf");
        entityManager.clear();

        assertThat(cvRepository.findIdByPublicIdAndUserId(cv.getPublicId(), owner)).contains(cv.getId());
    }

    @Test
    void findIdByPublicIdAndUserId_otherUsersCv_returnsEmpty() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        Cv othersCv = persistCv(other, "a.pdf");

        assertThat(cvRepository.findIdByPublicIdAndUserId(othersCv.getPublicId(), owner)).isEmpty();
    }

    // findPublicIdById

    @Test
    void findPublicIdById_existingCv_returnsPublicId() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Cv cv = persistCv(owner, "a.pdf");
        entityManager.clear();

        assertThat(cvRepository.findPublicIdById(cv.getId())).contains(cv.getPublicId());
    }

    @Test
    void findPublicIdById_unknownId_returnsEmpty() {
        Long owner = persistUser(entityManager, "owner@example.com");
        persistCv(owner, "a.pdf");

        assertThat(cvRepository.findPublicIdById(-1L)).isEmpty();
    }

    // findContentByIdAndUserId

    @Test
    void findContentByIdAndUserId_ownCv_returnsStoredContent() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Cv cv = persistCv(owner, "a.pdf");
        entityManager.clear();

        assertThat(cvRepository.findContentByIdAndUserId(cv.getId(), owner)).contains(CONTENT);
    }

    @Test
    void findContentByIdAndUserId_otherUsersCv_returnsEmpty() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        Cv cv = persistCv(owner, "a.pdf");
        entityManager.clear();

        assertThat(cvRepository.findContentByIdAndUserId(cv.getId(), other)).isEmpty();
    }

    // findReferencesByIds

    @Test
    void findReferencesByIds_someIds_returnsOnlyThoseCvsReferences() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Cv first = persistCv(owner, "a.pdf");
        persistCv(owner, "b.pdf");
        Cv third = entityManager.persistAndFlush(new Cv(owner, "cv-kotlin.pdf", CONTENT, "c.pdf"));
        entityManager.clear();

        assertThat(cvRepository.findReferencesByIds(List.of(first.getId(), third.getId(), -1L)))
                .containsExactlyInAnyOrder(
                        new CvReference(first.getId(), first.getPublicId(), FILE_NAME),
                        new CvReference(third.getId(), third.getPublicId(), "cv-kotlin.pdf"));
    }

    // deleteAllByUserId

    @Test
    void deleteAllByUserId_cvsOfSeveralUsers_deletesOnlyThatUsersCvs() {
        Long owner = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        persistCv(owner, "a.pdf");
        persistCv(owner, "b.pdf");
        persistCv(other, "c.pdf");

        cvRepository.deleteAllByUserId(owner);

        assertThat(countCvsInDatabase(owner)).isZero();
        assertThat(countCvsInDatabase(other)).isEqualTo(1);
    }

    @Test
    void deleteAllByUserId_userWithoutCvs_changesNothing() {
        Long withoutCvs = persistUser(entityManager, "owner@example.com");
        Long other = persistUser(entityManager, "other@example.com");
        persistCv(other, "a.pdf");

        assertThatCode(() -> cvRepository.deleteAllByUserId(withoutCvs)).doesNotThrowAnyException();

        assertThat(countCvsInDatabase(other)).isEqualTo(1);
    }

    private Cv persistCv(Long userId, String storageKey) {
        return entityManager.persistAndFlush(new Cv(userId, FILE_NAME, CONTENT, storageKey));
    }

    private long countCvsInDatabase(Long userId) {
        return countWhere(entityManager, "cv", "user_account_id", userId);
    }
}
