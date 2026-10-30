package com.joblens.support;

import com.joblens.authentication.domain.entity.User;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * Users for unit tests of the authentication module.
 */
public final class TestUsers {

    private TestUsers() {
    }

    // Only the database assigns the internal id, so a unit test has to set it by reflection.
    public static User persistedUser(long id, String email, String passwordHash) {
        User user = new User(email, passwordHash);
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
