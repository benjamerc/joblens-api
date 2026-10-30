package com.joblens.authentication.domain.entity;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UserTest {

    @Test
    void constructor_twoUsers_generatesDifferentPublicIds() {
        User first = new User("first@example.com", "hash");
        User second = new User("second@example.com", "hash");

        assertThat(first.getPublicId()).isNotEqualTo(second.getPublicId());
    }
}
