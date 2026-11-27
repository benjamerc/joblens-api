# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

JobLens is a Spring Boot 4.1 REST backend (Java 21, Maven) that stores its data in PostgreSQL. Users create job-search processes with search configurations. Job offers are collected and scored against each configuration. On request, a user can also get an AI analysis of an offer based on the process's active configuration and, if the process has a CV associated, the CV as well. The project is in an early stage: the full database schema exists, and the `authentication`, `cv`, `searchprocess` and `configuration` modules are implemented and tested. `offer` is in progress. It has a Get on Board client plus two domain ports, `OfferNormalizer` (completes experience and location) and `OfferScorer` (scores an offer against a configuration), both implemented with Groq. `GetOnBoardIngestionService` ties them together for one search process: it fetches offers, normalizes the new ones, scores those the process has not evaluated yet and saves each evaluation in `search_process_offer`. It runs in the background when a process gets its first configuration, and every few hours for all active processes. Re-scoring an offer under a new configuration is manual: `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/evaluations` scores it with the process's current configuration and saves one evaluation per configuration (409 if it already exists); it only happens when the user asks, never automatically. Evaluations live in `offer`; only `analysis` is still pending.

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

Integration tests start Postgres through Testcontainers, so they need Docker running (no `.env` required).

## Configuration

- `.env` is gitignored; create it by copying `.env.example`. It defines `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `POSTGRES_URL`, `JWT_SECRET` and `GROQ_API_KEY`. `docker-compose.yml` reads it, and Spring loads it through `spring.config.import: optional:file:.env[.properties]` in `application.yaml`.
- `spring.jpa.hibernate.ddl-auto: validate`: Hibernate never changes the schema. Every schema change needs a new Flyway migration in `src/main/resources/db/migration/` (`V2__...sql` and so on). JPA entities must match the migrated schema exactly, or startup fails. During development, while the schema is still evolving, V1 may be edited in place; after editing it, recreate the local database (for example `docker compose down -v`), because Flyway rejects the changed checksum. From the first deploy on, applied migrations are never edited and every change goes in a new version.
- `open-in-view: false`: load lazy associations inside transactional service methods, not in controllers.
- Security: `infrastructure/security/SecurityConfig` defines a stateless `SecurityFilterChain` (CSRF, HTTP Basic and form login disabled). `/auth/**` and `/error` are public; everything else requires authentication. `JwtAuthenticationFilter` reads `Authorization: Bearer <token>` and validates it through the `authentication` module's `AccessTokenAuthenticator` API. An invalid or missing token leaves the request unauthenticated. `SecurityErrorHandler` sends 401/403 errors to `GlobalExceptionHandler`.
- Token properties:
  - `app.security.jwt.secret`: comes from `JWT_SECRET` in `.env`.
  - `app.security.jwt.issuer` (`joblens`) and `app.security.jwt.access-token-ttl` (`15m`): set in `application.yaml`, bound to `JwtProperties`.
  - `app.auth.refresh-token-ttl` (`7d`): set in `application.yaml`, bound to `RefreshTokenProperties`.
- Groq properties (`app.offer.groq.*`, bound to `GroqProperties`): `model` is used for normalization (`openai/gpt-oss-120b`) and `scoring-model` for scoring (`openai/gpt-oss-20b`); `base-url`, `reasoning-effort` and `request-timeout` are set in `application.yaml`. `api-key` comes from `GROQ_API_KEY` and is not validated, so the application starts without it and Groq rejects the calls.
- Ingestion properties (`app.offer.ingestion.*`, bound to `IngestionProperties`), defaults in `application.yaml`: `max-offers-per-run` caps the offers sent to the LLM in one run, `delay-between-offers` is the wait after each of them (sized for Groq's rate limit), `enabled` turns on the listener and the scheduler (neither bean exists when it is false), `interval` is the wait between periodic cycles and `initial-delay` the wait before the first one. `enabled` is false in the test profile (`application-test.yaml`); set it to false locally to develop without calling Get on Board and Groq.
- Annotation processors in `pom.xml` (main and test compile), in this order: Lombok, `lombok-mapstruct-binding`, MapStruct (`mapstruct.version`, 1.6.3). `-Amapstruct.defaultComponentModel=spring` makes generated mappers Spring beans. `offer` maps with a MapStruct mapper (`OfferMapper`); the older modules map with a private `toResponse` in their service.

## Data model (`V1__create_initial_schema.sql`)

Conventions that entities and APIs must follow:
- Main tables have an internal `id BIGINT` identity PK and a `public_id UUID`. The API exposes only `public_id`; `id` is used for joins and foreign keys.
- Timestamps are `TIMESTAMP WITH TIME ZONE`. Every table has `created_at`, and mutable tables also have `updated_at`.
- Users are stored in `user_account`, because `user` is a reserved word in PostgreSQL. Foreign keys to it are named `user_account_id`.

Relationships:
- A `user_account` has many `cv`, `search_process` and `refresh_token` rows. Refresh tokens are stored as SHA-256 hashes (`CHAR(64)`) with an expiry date and a `revoked` flag. The `authentication` module uses this table to rotate refresh tokens (see Authentication).
- A `search_process` can have one optional `cv_id` and has many `configuration` rows. Changing the search adds a new configuration row, so earlier configurations are kept as history. `search_process.current_configuration_id` points to the active one; because the two tables reference each other, this FK is added with `ALTER TABLE` after both are created.
- `offer` rows are shared by all users and deduplicated by `url`. `search_process_offer` links offers to processes and stores the `score`, the `justification` (a short Spanish explanation of the score, at most 500 characters), `is_unread` and `created_at` (exposed as `receivedAt`); its composite PK is (`search_process_id`, `offer_id`, `configuration_id`). An offer can have one row per configuration in the same process; the list endpoint returns each offer once, with its latest row (the highest `configuration_id` breaks ties). `favourite_offer` stores favourites per process.
- `analysis` stores the analysis of an offer for a configuration (`offer_result`). It can also store how a CV matches the offer (`cv_result`, with an optional `cv_id`).

## Authentication

- Endpoints: `POST /auth/register`, `/auth/login`, `/auth/refresh` and `/auth/logout`. Refresh and logout take the refresh token in the request body.
- Access token: a JWT signed with HMAC (`Keys.hmacShaKeyFor`), with a 15-minute TTL, issuer `joblens` and subject = the user's `public_id`. The algorithm is HS256 only while `JWT_SECRET` is 32–47 bytes long; jjwt switches to HS384/HS512 for longer secrets.
- Refresh token: an opaque random value (32 bytes, Base64URL). Only its SHA-256 hash is stored.
- Every refresh revokes the token used and issues a new one. If a revoked token is used again, all of the user's sessions are revoked (`revokeAllByUserId`).
- Logout is idempotent: a token that is unknown or already revoked is ignored.
- Passwords are limited to 72 UTF-8 bytes, BCrypt's limit: every password field uses `@MaxUtf8Bytes(72)` (`authentication/web/validation`), because `@Size` counts UTF-16 chars and BCrypt rejects longer input with a 500.
- An access token without a subject or without `exp` is rejected like an invalid one (`JwtService.extractUserPublicId` returns empty, so protected endpoints answer 401 `ACCESS_TOKEN_INVALID`): jjwt only checks `exp` when present and returns a null subject when it is missing, empty or blank.

## Architecture

- Modular monolith under `com.joblens`: `authentication`, `cv`, `searchprocess`, `configuration`, `offer`, `analysis`, `infrastructure`.
- Each domain module has `api` / `domain` / `infrastructure` / `web` packages.
- A module never imports another module's entities or repositories, only its `api`.
- `searchprocess` publishes `SearchProcessActivated` (in its `api`) when a process gets its first configuration; `offer` listens to it to start ingestion.
- Global infrastructure lives in `infrastructure/{exception, security, config}`.
- No `ON DELETE CASCADE`. Every module that owns data linked to a user exposes a `deleteAllForUser` through its `api`, and `UserService.deleteAccount` calls each one, in the same transaction, before deleting the user.

## Code conventions

- Errors: throw `ApplicationException` with an `ErrorCode`; a single `GlobalExceptionHandler` maps them to responses.

## Tests

- JUnit 6 + Mockito + AssertJ. Test names follow `method_condition_expectedResult`. No `@DisplayName`. Keep Arrange-Act-Assert readable.
- Unit tests run without Spring. Web slices use `@WebMvcTest` with `@ImportWebSecurity`. Repository tests use `@JpaSliceTest`. Flow (end to end) tests use `@FlowIntegrationTest`. Both integration styles use Testcontainers (Postgres 18, `@ServiceConnection`) and the `test` profile.
- Run with `./mvnw -q test` (requires Docker). The full suite takes about 1 minute.
- Shared test code lives in `src/test/java/com/joblens/support/`: composed annotations (`JpaSliceTest`, `FlowIntegrationTest`, `ImportWebSecurity`), `DatabaseCleaner`, `ApiErrorAssertions`, `TestAuth`, `AuthFlowRequests`, `SqlFixtures`, `TestUsers`, `PdfTestFiles`. Reuse them before writing a new helper.
- Add a shared helper only when the same code appears 3 or more times in tests. Use plain static helpers, composition over inheritance, no test base classes. Helpers used by one class stay private in it.
- Keep literal error codes and paths in controller tests, so they check the real contract instead of the production enum. `GlobalExceptionHandlerTest` is the exception: it tests the handler itself and builds paths from the request.
- Keep the number of Spring contexts low (10 now: 1 flow, 1 JPA slice, 8 `@WebMvcTest`). Reuse the composed annotations; a new context configuration needs a reason.
- Avoid `verify` calls that only repeat a stub with the same arguments. Keep `verify` for void calls, `never()`, order and captured arguments, and when it is the only visible statement of what the test checks (for example `AuthServiceTest.login_mixedCaseEmailWithSpaces_looksUpNormalizedEmail`).
- A new or tightened test must be proven with a mutant: temporarily break the production behavior it targets and confirm the test fails, then restore the code exactly.
- Line endings: git's index stores LF (`core.autocrlf=true`), but working-tree files mix CRLF and LF. Preserve each file's line endings when editing.

## Git

- Conventional Commits in English, one atomic commit per feature.
- Scope = module name for module code (`authentication`), or the subpackage for global infra (`security`, `exception`); no scope for cross-cutting changes.
- Dependencies / `pom.xml` changes → `chore`.
- Never commit or push: the user does that.

## Working rules

- Don't modify production code without asking first.
- Keep answers concise and don't re-read files already read.
