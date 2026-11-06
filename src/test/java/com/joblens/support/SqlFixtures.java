package com.joblens.support;

import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;

import java.time.Instant;
import java.util.UUID;

/**
 * Native SQL shared by the repository tests.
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
}
