English | [Español](README.es.md)

# JobLens

A Spring Boot REST backend that collects job offers from Get on Board, scores them with AI against each user's search criteria, and analyzes offers against the user's CV.

**Live demo:** https://joblens-web.vercel.app

**Live API:** `https://joblens-api-62y8.onrender.com/api/v1`. It runs on a free plan, so the first request after a period of inactivity can take a couple of minutes.

![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F?logo=springboot&logoColor=white)
![Spring Security](https://img.shields.io/badge/Spring%20Security-6DB33F?logo=springsecurity&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-18-4169E1?logo=postgresql&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-CC0200?logo=flyway&logoColor=white)
![JWT](https://img.shields.io/badge/JWT-000000?logo=jsonwebtokens&logoColor=white)
![Groq](https://img.shields.io/badge/Groq-F55036)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)
![OpenAPI](https://img.shields.io/badge/OpenAPI-3.0.3-6BA539?logo=openapiinitiative&logoColor=white)
![Testcontainers](https://img.shields.io/badge/Testcontainers-291A3F)
![Tests](https://img.shields.io/badge/tests-1269%20passing-brightgreen)

---

## What it does

A user creates **search processes**. Each process has a **configuration** (job position, technologies, experience, location, work mode, excluded keywords) and can have a **CV**. JobLens fetches matching offers from Get on Board, scores each one from 0 to 100 with a short justification in Spanish, and keeps the results per process.

- **Accounts:** register, log in, refresh and log out, change the password, delete the account.
- **CVs:** upload PDF CVs (validated and stored on disk), list them, download them.
- **Search processes:** create, update, pause, resume and delete them; attach a CV; switch the active configuration.
- **Configurations:** every change of criteria is a new configuration, so earlier ones stay as history.
- **Offers:** paginated, sortable list per process, offer detail with its evaluation history, favourites, read/unread state.
- **Ingestion:** runs in the background when a process gets its first configuration, then every 6 hours for all active processes.
- **Manual re-evaluation:** scores an offer again with the process's current configuration, only when the user asks.
- **AI analysis:** on request, relevance, application tips, CV strengths, gaps and suggestions for one offer, based on the active configuration and CV.

## Highlights

| Area | How it works, and where |
|---|---|
| **Refresh token rotation** | Refresh tokens are opaque random values. Only their SHA-256 hash is stored. Every refresh revokes the token it used, and reusing a revoked token revokes all of the user's sessions (`RefreshTokenService`). Changing the password also revokes every session (`UserService.changePassword`). |
| **Password and email rules** | Passwords must be 8+ characters and at most 72 UTF-8 bytes, BCrypt's input limit, checked by the custom `@MaxUtf8Bytes(72)` constraint instead of `@Size`. Emails are trimmed and lower-cased before lookup (`AuthService`). |
| **Ownership isolation** | Resources are loaded by public ID and owner together (`findByPublicIdAndUserId` in the CV and search process repositories). Another user's resource returns the same 404 as a missing one. |
| **Module boundaries** | Six domain modules. No module imports another module's domain, web or infrastructure classes; they only use each other's `api` package (e.g. `ConfigurationService` uses `SearchProcessApi`). |
| **Uniform errors** | One `ErrorCode` enum (37 codes, each with its HTTP status and fixed message), one `GlobalExceptionHandler`, one JSON body (`ApiError`). 401/403 errors from Spring Security go through the same handler (`SecurityErrorHandler`). Error responses are always `application/json`, whatever the `Accept` header. |
| **AI behind ports** | `OfferNormalizer`, `OfferScorer` and `OfferAnalyzer` are domain interfaces with Groq adapters. All three share one `GroqClient`, which retries on 429 rate limits. Answers are validated: e.g. `GroqOfferScorer` rejects a score that is not an integer from 0 to 100. A failed AI call saves nothing (503). |
| **Background ingestion** | Runs `@Async` after the activating transaction commits (`GetOnBoardIngestionListener`). Each process has at most one run at a time. A run sends at most 20 offers to the LLM, with a 15 s pause between them. Offers are deduplicated by URL and shared between users. |
| **Offer cleanup** | Daily at 04:00 (`OfferCleanupScheduler`), deletes offers stored more than 365 days ago that no process evaluated since, in batches of 500, one transaction per batch. |
| **Usage limits** | Per user: 10 CVs, 5 search processes, and over a rolling 24 hours (in memory) 20 manual evaluations, 10 analyses and 5 immediate ingestions (`EvaluationRateLimiter`, `AnalysisRateLimiter`, `ImmediateIngestionRateLimiter`). |
| **Schema under control** | Flyway owns the schema (9 tables) and Hibernate only validates it (`ddl-auto: validate`). Tables have an internal `BIGINT` key plus a `public_id UUID`, and only the UUID is exposed. |
| **Hand-written OpenAPI** | `openapi.yaml` describes 29 operations. `OpenApiController` serves it with Swagger UI from the `swagger-ui` webjar, without Springdoc. Both are off by default, and webjars are denied when they are off (`SecurityConfig`). A contract test (`OpenApiContractTest`) exercises all 29 operations and checks their responses against the spec, and a guard fails the build if an operation is left uncovered. |
| **Tests** | 1269 tests: unit, web slice, repository and end-to-end flow tests, with the integration tests on a real PostgreSQL 18 through Testcontainers. |

## Architecture

A modular monolith under `com.joblens`. Each domain module has `api` / `domain` / `infrastructure` / `web` packages (`configuration` has no `infrastructure`).

```mermaid
flowchart LR
    client["HTTP client"] --> filter["JwtAuthenticationFilter<br/>Spring Security"]
    filter --> web["web controllers<br/>/api/v1"]

    subgraph modules["Domain modules (talk to each other only through api packages)"]
        auth["authentication"]
        cv["cv"]
        sp["searchprocess"]
        conf["configuration"]
        offer["offer"]
        analysis["analysis"]
    end

    web --> modules
    modules --> db[("PostgreSQL 18<br/>Flyway")]
    cv --> disk[("Local file storage<br/>./data/cvs")]
    offer --> gob["Get on Board API"]
    offer --> llm["infrastructure/llm<br/>GroqClient"]
    analysis --> llm
    llm --> groq["Groq API"]
    sp -.->|SearchProcessActivated| offer
```

<details>
<summary><b>Package structure</b></summary>

```text
com.joblens
├── authentication   Register, login, refresh token rotation, logout, account and password management
├── cv               PDF upload and validation (PDFBox), text extraction, local storage, download
├── searchprocess    Search process lifecycle (pause, resume, CV, active configuration); publishes SearchProcessActivated
├── configuration    Search criteria; each change is a new row, kept as history
├── offer            Get on Board client, ingestion and cleanup jobs, normalization and scoring ports, offers, evaluations, favourites
├── analysis         AI analysis of an offer against the active configuration and CV
└── infrastructure
    ├── config       Base path and clock configuration
    ├── exception    ErrorCode, ApiError, GlobalExceptionHandler
    ├── llm          Shared Groq client and LlmClientException
    ├── security     SecurityConfig, JWT filter, CORS, security error handler
    └── web          PageResponse and the OpenAPI / Swagger UI controller
```

</details>

### Main flow: activating a search process

Setting a process's first configuration triggers the first ingestion in the background. The HTTP response does not wait for it.

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant SP as SearchProcessService
    participant L as GetOnBoardIngestionListener
    participant I as GetOnBoardIngestionService
    participant GOB as Get on Board
    participant Groq
    participant DB as PostgreSQL

    User->>SP: PUT /search-processes/{publicId}/configuration/{configurationPublicId}
    SP->>DB: set current configuration
    SP-->>L: SearchProcessActivated (first configuration only)
    SP-->>User: 200 OK
    Note over L: runs @Async after the transaction commits
    L->>I: runImmediate(searchProcessId, userId)
    I->>I: check the daily immediate-ingestion limit
    I->>GOB: fetch offers for the criteria
    loop each offer not yet evaluated by the process (max 20 per run)
        I->>Groq: normalize experience and location (new offers only)
        I->>DB: save offer (deduplicated by URL)
        I->>Groq: score 0-100 with justification
        I->>DB: save evaluation in search_process_offer
    end
```

## Tech stack

| Layer | Technology |
|---|---|
| Language and framework | Java 21, Spring Boot 4.1 (Web MVC, Data JPA, Security, Validation, RestClient) |
| Database | PostgreSQL 18, Flyway |
| Authentication | JWT (jjwt 0.13), BCrypt |
| AI | Groq (`openai/gpt-oss-120b` for normalization and analysis, `openai/gpt-oss-20b` for scoring) |
| Files and parsing | Apache PDFBox 3 (CVs), jsoup (offer HTML) |
| Mapping | MapStruct, Lombok |
| API docs | Hand-written OpenAPI 3.0.3, Swagger UI webjar |
| Tests | JUnit, Mockito, AssertJ, Testcontainers |
| Tooling | Maven Wrapper, Docker Compose |

## Getting started

**Requirements:** JDK 21 and Docker. Maven is not needed: the repository includes the Maven Wrapper.

```bash
# 1. Clone the repository
git clone https://github.com/benjamerc/joblens-api.git
cd joblens-api

# 2. Create your local configuration
cp .env.example .env        # then set POSTGRES_PASSWORD, JWT_SECRET and GROQ_API_KEY
openssl rand -base64 48     # a JWT_SECRET value: used as raw text, must be at least 32 bytes

# 3. Start PostgreSQL 18 (reads .env)
docker compose up -d

# 4. Run the application (Flyway creates the schema on startup)
./mvnw spring-boot:run      # Windows PowerShell: .\mvnw.cmd spring-boot:run
```

The API is served at `http://localhost:8080/api/v1`.

Without `GROQ_API_KEY` the application still starts, but scoring, normalization and analyses fail. To develop without calling Get on Board and Groq, set `app.offer.ingestion.enabled` to `false`.

## Configuration

Spring loads `.env` through `spring.config.import`, and `docker-compose.yml` reads it too.

| Variable | Purpose | Default |
|---|---|---|
| `POSTGRES_DB` | Database name (Docker Compose) | Required |
| `POSTGRES_USER` | Database user | Required |
| `POSTGRES_PASSWORD` | Database password | Required |
| `POSTGRES_URL` | JDBC URL, e.g. `jdbc:postgresql://localhost:5432/joblens` | Required |
| `JWT_SECRET` | HMAC key that signs access tokens, at least 32 bytes | Required |
| `GROQ_API_KEY` | Groq API key | Empty (AI calls fail) |
| `CORS_ALLOWED_ORIGINS` | Comma-separated allowed origins | `http://localhost:3000,http://localhost:5173` |
| `OPENAPI_ENABLED` | Serves `/openapi.yaml` and `/swagger-ui` | `false` (`.env.example` sets `true`) |

<details>
<summary><b>Other settings in <code>application.yaml</code></b></summary>

| Property | Default |
|---|---|
| `app.security.jwt.access-token-ttl` / `app.auth.refresh-token-ttl` | `15m` / `7d` |
| `app.cv.max-file-size`, `max-pages`, `max-text-length`, `max-per-user` | `3MB`, `10`, `20000`, `10` |
| `app.search-process.max-per-user` | `5` |
| `app.offer.ingestion.interval`, `max-offers-per-run`, `delay-between-offers` | `6h`, `20`, `15s` |
| `app.offer.evaluation.max-per-user-per-day` | `20` |
| `app.offer.immediate-ingestion.max-per-user-per-day` | `5` |
| `app.analysis.max-per-user-per-day` | `10` |
| `app.offer.cleanup.cron`, `retention`, `batch-size` | `0 0 4 * * *`, `365d`, `500` |

</details>

## API documentation

- **Full reference:** [docs/API_DOCUMENTATION.md](docs/API_DOCUMENTATION.md): every endpoint, its validation rules, error codes, limits and examples.
- **Interactive:** with `OPENAPI_ENABLED=true`, Swagger UI is at `http://localhost:8080/swagger-ui` and the spec at `http://localhost:8080/openapi.yaml` (outside the API base path). Both are off by default.

All endpoints are under `/api/v1`. Only `/auth/**` is public; everything else needs `Authorization: Bearer <accessToken>`.

| Group | Base path | Operations |
|---|---|---|
| Authentication | `/auth` | 4 |
| Users | `/users/me` | 3 |
| CVs | `/cvs` | 3 |
| Search processes | `/search-processes` | 9 |
| Configurations | `/search-processes/{id}/configurations` | 3 |
| Offers | `/search-processes/{id}/offers` | 5 |
| Analyses | `/search-processes/{id}/offers/{offerId}/analyses` | 2 |
| **Total** | | **29** |

**Example: log in**

```bash
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email": "john.doe@example.com", "password": "S3cure-Passw0rd"}'
```

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "refreshToken": "q3Zr8YkT1mVbN0xWcH5sLpE2uJ9aFgD7iRoK4tSyX6w",
  "expiresInSeconds": 900
}
```

Every error has the same shape:

```json
{
  "code": "VALIDATION_ERROR",
  "message": "Validation failed for the request",
  "path": "/api/v1/auth/login",
  "timestamp": "2026-12-03T14:05:09.123456Z",
  "details": [{ "field": "email", "message": "must be a well-formed email address" }]
}
```

## Testing

Docker must be running: integration tests start PostgreSQL 18 with Testcontainers. No `.env` is needed.

```bash
./mvnw test                                        # all tests
./mvnw test -Dtest=CvControllerTest                # one class
```

**1269 tests**, 0 failures in the last full run (about 1.5 minutes).

| Kind | Setup | What it covers |
|---|---|---|
| Unit | Plain JUnit + Mockito, no Spring | Services, validators, mappers, Groq adapters, rate limiters |
| Web slice | `@WebMvcTest` + `@ImportWebSecurity` | Controllers, validation, security and the JSON error contract |
| Repository | `@JpaSliceTest` (Testcontainers) | Queries and mappings against the Flyway schema |
| Flow | `@FlowIntegrationTest` (Testcontainers) | End-to-end HTTP flows per module |
| Contract | `@FlowIntegrationTest` (Testcontainers) + OpenAPI validator | All 29 operations and 37 error cases, checked against `openapi.yaml` |

Tests never call Get on Board or Groq: the LLM ports are replaced with mocks or fakes, and ingestion is disabled in the `test` profile.

## Author

**Benjamín Merchán**
GitHub: [@benjamerc](https://github.com/benjamerc)

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE).
