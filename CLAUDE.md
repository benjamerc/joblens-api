# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

JobLens is a Spring Boot 4.1 REST backend (Java 21, Maven) that stores its data in PostgreSQL. Users create job-search processes with search configurations. Job offers are collected and scored against each configuration. On request, a user can also get an AI analysis of an offer based on the process's active configuration and, if the process has a CV associated, the CV as well. The project is in an early stage: the database schema exists, but the only Java code is the entry point `com.joblens.JoblensApplication`.

## Commands

Use the Maven wrapper: `.\mvnw.cmd` in PowerShell, `./mvnw` in bash.

```bash
docker compose up -d                                     # start PostgreSQL 18 (reads .env)
./mvnw spring-boot:run                                   # run the app
./mvnw clean package                                     # build (runs tests)
./mvnw test                                              # all tests
./mvnw test -Dtest=JoblensApplicationTests               # single test class
./mvnw test -Dtest=JoblensApplicationTests#contextLoads  # single test method
```

`@SpringBootTest` tests load the full context, so they need Postgres running and a `.env` file.

## Configuration

- `.env` is gitignored; create it by copying `.env.example`. It defines `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` and `POSTGRES_URL`. `docker-compose.yml` reads it, and Spring loads it through `spring.config.import: optional:file:.env[.properties]` in `application.yaml`.
- `spring.jpa.hibernate.ddl-auto: validate`: Hibernate never changes the schema. Every schema change needs a new Flyway migration in `src/main/resources/db/migration/` (`V2__...sql` and so on). JPA entities must match the migrated schema exactly, or startup fails. Never edit a migration that has already been applied.
- `open-in-view: false`: load lazy associations inside transactional service methods, not in controllers.
- Spring Security is on the classpath, but no `SecurityFilterChain` is defined yet. Until one exists, every endpoint is protected by Spring's default generated user.
- Lombok is configured as an annotation processor in `pom.xml`.

## Data model (`V1__create_initial_schema.sql`)

Conventions that entities and APIs must follow:
- Main tables have an internal `id BIGINT` identity PK and a `public_id UUID`. The API exposes only `public_id`; `id` is used for joins and foreign keys.
- Timestamps are `TIMESTAMP WITH TIME ZONE`. Every table has `created_at`, and mutable tables also have `updated_at`.
- Users are stored in `user_account`, because `user` is a reserved word in PostgreSQL. Foreign keys to it are named `user_account_id`.

Relationships:
- A `user_account` has many `cv`, `search_process` and `refresh_token` rows. Refresh tokens are stored as SHA-256 hashes (`CHAR(64)`) with an expiry date and a `revoked` flag. This schema is meant for JWT access tokens with rotating refresh tokens.
- A `search_process` can have one optional `cv_id` and has many `configuration` rows. Changing the search adds a new configuration row, so earlier configurations are kept as history. `search_process.current_configuration_id` points to the active one; because the two tables reference each other, this FK is added with `ALTER TABLE` after both are created.
- `offer` rows are shared by all users and deduplicated by `url`. `search_process_offer` links offers to processes and stores the `score`; its composite PK is (`search_process_id`, `offer_id`, `configuration_id`). `favourite_offer` stores favourites per process.
- `analysis` stores the analysis of an offer for a configuration (`offer_result`). It can also store how a CV matches the offer (`cv_result`, with an optional `cv_id`).