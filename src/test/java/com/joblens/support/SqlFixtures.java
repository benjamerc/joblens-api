package com.joblens.support;

import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

/**
 * Native SQL shared by the repository tests and, through JdbcTemplate, by the flow tests.
 */
public final class SqlFixtures {

    private SqlFixtures() {
    }

    // Inserted with SQL so a module's tests don't depend on the authentication module's User entity.
    public static Long persistUser(TestEntityManager entityManager, String email) {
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

    // Inserted with SQL so a module's tests don't depend on the searchprocess module's SearchProcess entity.
    public static Long persistSearchProcess(TestEntityManager entityManager, Long userId, String name) {
        Number id = (Number) entityManager.getEntityManager()
                .createNativeQuery("""
                        insert into search_process (public_id, name, status, user_account_id, created_at, updated_at)
                        values (:publicId, :name, 'ACTIVE', :userId, now(), now())
                        returning id""")
                .setParameter("publicId", UUID.randomUUID())
                .setParameter("name", name)
                .setParameter("userId", userId)
                .getSingleResult();
        return id.longValue();
    }

    public static long countWhere(TestEntityManager entityManager, String table, String column, Long id) {
        Number count = (Number) entityManager.getEntityManager()
                .createNativeQuery("select count(*) from " + table + " where " + column + " = :id")
                .setParameter("id", id)
                .getSingleResult();
        return count.longValue();
    }

    public static void setCreatedAt(TestEntityManager entityManager, String table, Long id, Instant createdAt) {
        entityManager.getEntityManager()
                .createNativeQuery("update " + table + " set created_at = :createdAt where id = :id")
                .setParameter("createdAt", createdAt)
                .setParameter("id", id)
                .executeUpdate();
    }

    // Inserted with SQL so a module's tests don't depend on the offer module's Offer entity. The url is unique per
    // call, since offer rows are deduplicated by url.
    public static Long persistOffer(JdbcTemplate jdbcTemplate) {
        return jdbcTemplate.queryForObject("""
                insert into offer (public_id, title, description, url, technologies, work_mode, job_platform,
                                   advertiser, publication_date, created_at)
                values (?, 'Backend developer', 'Java and Spring', ?, 'Java, Spring', 'REMOTE', 'GET_ON_BOARD',
                        'Acme', now(), now())
                returning id""", Long.class, UUID.randomUUID(), "https://example.com/jobs/" + UUID.randomUUID());
    }

    public static void persistEvaluation(JdbcTemplate jdbcTemplate, Long searchProcessId, Long offerId,
                                         Long configurationId, int score, Instant receivedAt) {
        jdbcTemplate.update("""
                insert into search_process_offer (search_process_id, offer_id, configuration_id, score,
                                                  justification, created_at)
                values (?, ?, ?, ?, 'Buen encaje', ?)""",
                searchProcessId, offerId, configurationId, score, receivedAt.atOffset(ZoneOffset.UTC));
    }
}
