package com.joblens;

import com.joblens.support.JpaSliceTest;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

@JpaSliceTest
class FlywayMigrationsTest {

    @Autowired
    private Flyway flyway;

    @Test
    void schema_contextStartedWithDdlValidate_hasNoPendingMigrations() {
        assertThat(flyway.info().applied()).isNotEmpty();
        assertThat(flyway.info().pending()).isEmpty();
    }
}
