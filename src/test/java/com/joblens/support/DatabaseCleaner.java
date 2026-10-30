package com.joblens.support;

import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

/**
 * Empties every application table. Flow tests commit their data, so they call this before and after each
 * test: the other test classes share the database and some insert the same emails.
 */
@TestComponent
public class DatabaseCleaner {

    private final JdbcTemplate jdbcTemplate;

    public DatabaseCleaner(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void clean() {
        List<String> tables = jdbcTemplate.queryForList("""
                select table_name from information_schema.tables
                where table_schema = current_schema()
                  and table_type = 'BASE TABLE'
                  and table_name <> 'flyway_schema_history'""", String.class);
        jdbcTemplate.execute("truncate table " + String.join(", ", tables) + " cascade");
    }
}
