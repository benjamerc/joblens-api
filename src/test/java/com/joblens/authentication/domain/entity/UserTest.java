package com.joblens.authentication.domain.entity;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserTest {

    @Test
    void constructor_newUser_generatesPublicId() {
        User user = new User("user@example.com", "hash");

        assertThat(user.getPublicId()).isNotNull();
    }

    @Test
    void constructor_twoUsers_generatesDifferentPublicIds() {
        User first = new User("first@example.com", "hash");
        User second = new User("second@example.com", "hash");

        assertThat(first.getPublicId()).isNotEqualTo(second.getPublicId());
    }

    @Test
    void constructor_emailAndHash_storesBoth() {
        User user = new User("user@example.com", "hash");

        assertThat(user.getEmail()).isEqualTo("user@example.com");
        assertThat(user.getPasswordHash()).isEqualTo("hash");
    }

    @Test
    void changePasswordHash_newHash_replacesHash() {
        User user = new User("user@example.com", "old-hash");

        user.changePasswordHash("new-hash");

        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
    }
}
