[English](README.md) | Español

# JobLens

Un backend REST en Spring Boot que recopila ofertas de trabajo de Get on Board, las puntúa con IA según los criterios de búsqueda de cada usuario y analiza las ofertas en relación con el CV del usuario.

**Demo en vivo:** https://joblens-web.vercel.app

**API en vivo:** `https://joblens-api-62y8.onrender.com/api/v1`. Se ejecuta en un plan gratuito, así que la primera solicitud tras un período de inactividad puede tardar un par de minutos.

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

## Qué hace

Un usuario crea **procesos de búsqueda**. Cada proceso tiene una **configuración** (puesto, tecnologías, experiencia, ubicación, modalidad de trabajo, palabras clave excluidas) y puede tener un **CV**. JobLens obtiene las ofertas que coinciden desde Get on Board, puntúa cada una de 0 a 100 con una breve justificación en español y guarda los resultados por proceso.

- **Cuentas:** registro, inicio de sesión, renovación y cierre de sesión, cambio de contraseña, eliminación de la cuenta.
- **CVs:** subida de CVs en PDF (validados y guardados en disco), listado y descarga.
- **Procesos de búsqueda:** crearlos, actualizarlos, pausarlos, reanudarlos y eliminarlos; asociarles un CV; cambiar la configuración activa.
- **Configuraciones:** cada cambio de criterios es una nueva configuración, así que las anteriores quedan como historial.
- **Ofertas:** listado paginado y ordenable por proceso, detalle de la oferta con su historial de evaluaciones, favoritos, estado leído/no leído.
- **Ingesta:** se ejecuta en segundo plano cuando un proceso recibe su primera configuración y luego cada 6 horas para todos los procesos activos.
- **Reevaluación manual:** vuelve a puntuar una oferta con la configuración actual del proceso, solo cuando el usuario lo pide.
- **Análisis con IA:** a pedido, relevancia, consejos para postular, fortalezas del CV, brechas y sugerencias para una oferta, según la configuración activa y el CV.

## Puntos destacados

| Área | Cómo funciona, y dónde |
|---|---|
| **Rotación de refresh tokens** | Los refresh tokens son valores aleatorios opacos. Solo se guarda su hash SHA-256. Cada renovación revoca el token usado, y reutilizar un token revocado revoca todas las sesiones del usuario (`RefreshTokenService`). Cambiar la contraseña también revoca todas las sesiones (`UserService.changePassword`). |
| **Reglas de contraseña y email** | Las contraseñas deben tener 8 o más caracteres y como máximo 72 bytes en UTF-8, el límite de entrada de BCrypt, verificado con la restricción propia `@MaxUtf8Bytes(72)` en lugar de `@Size`. Los emails se recortan y se pasan a minúsculas antes de buscarlos (`AuthService`). |
| **Aislamiento por propietario** | Los recursos se cargan por ID público y propietario a la vez (`findByPublicIdAndUserId` en los repositorios de CV y de procesos de búsqueda). El recurso de otro usuario devuelve el mismo 404 que uno inexistente. |
| **Límites entre módulos** | Seis módulos de dominio. Ningún módulo importa clases de domain, web o infrastructure de otro módulo; solo usan el paquete `api` de los demás (p. ej. `ConfigurationService` usa `SearchProcessApi`). |
| **Errores uniformes** | Un enum `ErrorCode` (37 códigos, cada uno con su estado HTTP y su mensaje fijo), un `GlobalExceptionHandler`, un cuerpo JSON (`ApiError`). Los errores 401/403 de Spring Security pasan por el mismo handler (`SecurityErrorHandler`). Las respuestas de error son siempre `application/json`, sea cual sea el header `Accept`. |
| **IA detrás de puertos** | `OfferNormalizer`, `OfferScorer` y `OfferAnalyzer` son interfaces del dominio con adaptadores para Groq. Los tres comparten un `GroqClient`, que reintenta ante límites de tasa 429. Las respuestas se validan: p. ej. `GroqOfferScorer` rechaza un puntaje que no sea un entero de 0 a 100. Una llamada a la IA que falla no guarda nada (503). |
| **Ingesta en segundo plano** | Se ejecuta con `@Async` después de que se confirma la transacción que activa el proceso (`GetOnBoardIngestionListener`). Cada proceso tiene como máximo una ejecución a la vez. Una ejecución envía como máximo 20 ofertas al LLM, con una pausa de 15 s entre ellas. Las ofertas se deduplican por URL y se comparten entre usuarios. |
| **Limpieza de ofertas** | Todos los días a las 04:00 (`OfferCleanupScheduler`), elimina las ofertas guardadas hace más de 365 días que ningún proceso evaluó desde entonces, en lotes de 500, una transacción por lote. |
| **Límites de uso** | Por usuario: 10 CVs, 5 procesos de búsqueda y, en una ventana móvil de 24 horas (en memoria), 20 evaluaciones manuales, 10 análisis y 5 ingestas inmediatas (`EvaluationRateLimiter`, `AnalysisRateLimiter`, `ImmediateIngestionRateLimiter`). |
| **Esquema bajo control** | Flyway es dueño del esquema (9 tablas) y Hibernate solo lo valida (`ddl-auto: validate`). Las tablas tienen una clave interna `BIGINT` más un `public_id UUID`, y solo se expone el UUID. |
| **OpenAPI escrito a mano** | `openapi.yaml` describe 29 operaciones. `OpenApiController` lo sirve junto con Swagger UI desde el webjar `swagger-ui`, sin Springdoc. Ambos están desactivados por defecto, y los webjars se deniegan cuando están desactivados (`SecurityConfig`). Un test de contrato (`OpenApiContractTest`) ejecuta las 29 operaciones y comprueba sus respuestas contra la especificación, y una guarda hace fallar el build si alguna operación queda sin cubrir. |
| **Tests** | 1269 tests: unitarios, de capa web, de repositorio y de flujo de extremo a extremo, con los tests de integración sobre un PostgreSQL 18 real mediante Testcontainers. |

## Arquitectura

Un monolito modular bajo `com.joblens`. Cada módulo de dominio tiene los paquetes `api` / `domain` / `infrastructure` / `web` (`configuration` no tiene `infrastructure`).

```mermaid
flowchart LR
    client["Cliente HTTP"] --> filter["JwtAuthenticationFilter<br/>Spring Security"]
    filter --> web["Controladores web<br/>/api/v1"]

    subgraph modules["Módulos de dominio (se comunican entre sí solo mediante los paquetes api)"]
        auth["authentication"]
        cv["cv"]
        sp["searchprocess"]
        conf["configuration"]
        offer["offer"]
        analysis["analysis"]
    end

    web --> modules
    modules --> db[("PostgreSQL 18<br/>Flyway")]
    cv --> disk[("Almacenamiento local de archivos<br/>./data/cvs")]
    offer --> gob["API de Get on Board"]
    offer --> llm["infrastructure/llm<br/>GroqClient"]
    analysis --> llm
    llm --> groq["API de Groq"]
    sp -.->|SearchProcessActivated| offer
```

<details>
<summary><b>Estructura de paquetes</b></summary>

```text
com.joblens
├── authentication   Registro, inicio de sesión, rotación de refresh tokens, cierre de sesión, gestión de cuenta y contraseña
├── cv               Subida y validación de PDF (PDFBox), extracción de texto, almacenamiento local, descarga
├── searchprocess    Ciclo de vida del proceso de búsqueda (pausa, reanudación, CV, configuración activa); publica SearchProcessActivated
├── configuration    Criterios de búsqueda; cada cambio es una fila nueva, guardada como historial
├── offer            Cliente de Get on Board, tareas de ingesta y limpieza, puertos de normalización y puntuación, ofertas, evaluaciones, favoritos
├── analysis         Análisis con IA de una oferta según la configuración activa y el CV
└── infrastructure
    ├── config       Configuración de la ruta base y del reloj
    ├── exception    ErrorCode, ApiError, GlobalExceptionHandler
    ├── llm          Cliente de Groq compartido y LlmClientException
    ├── security     SecurityConfig, filtro JWT, CORS, handler de errores de seguridad
    └── web          PageResponse y el controlador de OpenAPI / Swagger UI
```

</details>

### Flujo principal: activar un proceso de búsqueda

Asignar la primera configuración de un proceso dispara la primera ingesta en segundo plano. La respuesta HTTP no la espera.

```mermaid
sequenceDiagram
    autonumber
    actor User as Usuario
    participant SP as SearchProcessService
    participant L as GetOnBoardIngestionListener
    participant I as GetOnBoardIngestionService
    participant GOB as Get on Board
    participant Groq
    participant DB as PostgreSQL

    User->>SP: PUT /search-processes/{publicId}/configuration/{configurationPublicId}
    SP->>DB: asigna la configuración actual
    SP-->>L: SearchProcessActivated (solo con la primera configuración)
    SP-->>User: 200 OK
    Note over L: se ejecuta con @Async después de confirmar la transacción
    L->>I: runImmediate(searchProcessId, userId)
    I->>I: verifica el límite diario de ingestas inmediatas
    I->>GOB: obtiene ofertas según los criterios
    loop cada oferta que el proceso aún no evaluó (máximo 20 por ejecución)
        I->>Groq: normaliza experiencia y ubicación (solo ofertas nuevas)
        I->>DB: guarda la oferta (deduplicada por URL)
        I->>Groq: puntúa de 0 a 100 con justificación
        I->>DB: guarda la evaluación en search_process_offer
    end
```

## Stack tecnológico

| Capa | Tecnología |
|---|---|
| Lenguaje y framework | Java 21, Spring Boot 4.1 (Web MVC, Data JPA, Security, Validation, RestClient) |
| Base de datos | PostgreSQL 18, Flyway |
| Autenticación | JWT (jjwt 0.13), BCrypt |
| IA | Groq (`openai/gpt-oss-120b` para normalización y análisis, `openai/gpt-oss-20b` para puntuación) |
| Archivos y parsing | Apache PDFBox 3 (CVs), jsoup (HTML de las ofertas) |
| Mapeo | MapStruct, Lombok |
| Documentación de la API | OpenAPI 3.0.3 escrito a mano, webjar de Swagger UI |
| Tests | JUnit, Mockito, AssertJ, Testcontainers |
| Herramientas | Maven Wrapper, Docker Compose |

## Primeros pasos

**Requisitos:** JDK 21 y Docker. No hace falta Maven: el repositorio incluye el Maven Wrapper.

```bash
# 1. Clona el repositorio
git clone https://github.com/benjamerc/joblens-api.git
cd joblens-api

# 2. Crea tu configuración local
cp .env.example .env        # luego asigna POSTGRES_PASSWORD, JWT_SECRET y GROQ_API_KEY
openssl rand -base64 48     # un valor para JWT_SECRET: se usa como texto tal cual, debe tener al menos 32 bytes

# 3. Levanta PostgreSQL 18 (lee .env)
docker compose up -d

# 4. Ejecuta la aplicación (Flyway crea el esquema al arrancar)
./mvnw spring-boot:run      # En Windows PowerShell: .\mvnw.cmd spring-boot:run
```

La API se sirve en `http://localhost:8080/api/v1`.

Sin `GROQ_API_KEY` la aplicación arranca igual, pero la puntuación, la normalización y los análisis fallan. Para desarrollar sin llamar a Get on Board ni a Groq, asigna `false` a `app.offer.ingestion.enabled`.

## Configuración

Spring carga `.env` mediante `spring.config.import`, y `docker-compose.yml` también lo lee.

| Variable | Propósito | Valor por defecto |
|---|---|---|
| `POSTGRES_DB` | Nombre de la base de datos (Docker Compose) | Obligatoria |
| `POSTGRES_USER` | Usuario de la base de datos | Obligatoria |
| `POSTGRES_PASSWORD` | Contraseña de la base de datos | Obligatoria |
| `POSTGRES_URL` | URL JDBC, p. ej. `jdbc:postgresql://localhost:5432/joblens` | Obligatoria |
| `JWT_SECRET` | Clave HMAC que firma los access tokens, de al menos 32 bytes | Obligatoria |
| `GROQ_API_KEY` | API key de Groq | Vacía (las llamadas a la IA fallan) |
| `CORS_ALLOWED_ORIGINS` | Orígenes permitidos, separados por comas | `http://localhost:3000,http://localhost:5173` |
| `OPENAPI_ENABLED` | Sirve `/openapi.yaml` y `/swagger-ui` | `false` (`.env.example` lo pone en `true`) |

<details>
<summary><b>Otros ajustes en <code>application.yaml</code></b></summary>

| Propiedad | Valor por defecto |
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

## Documentación de la API

- **Referencia completa:** [docs/API_DOCUMENTATION.es.md](docs/API_DOCUMENTATION.es.md): cada endpoint, sus reglas de validación, códigos de error, límites y ejemplos.
- **Interactiva:** con `OPENAPI_ENABLED=true`, Swagger UI está en `http://localhost:8080/swagger-ui` y la especificación en `http://localhost:8080/openapi.yaml` (fuera de la ruta base de la API). Ambos están desactivados por defecto.

Todos los endpoints están bajo `/api/v1`. Solo `/auth/**` es público; todo lo demás requiere `Authorization: Bearer <accessToken>`.

| Grupo | Ruta base | Operaciones |
|---|---|---|
| Autenticación | `/auth` | 4 |
| Usuarios | `/users/me` | 3 |
| CVs | `/cvs` | 3 |
| Procesos de búsqueda | `/search-processes` | 9 |
| Configuraciones | `/search-processes/{id}/configurations` | 3 |
| Ofertas | `/search-processes/{id}/offers` | 5 |
| Análisis | `/search-processes/{id}/offers/{offerId}/analyses` | 2 |
| **Total** | | **29** |

**Ejemplo: iniciar sesión**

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

Todos los errores tienen la misma forma:

```json
{
  "code": "VALIDATION_ERROR",
  "message": "Validation failed for the request",
  "path": "/api/v1/auth/login",
  "timestamp": "2026-12-03T14:05:09.123456Z",
  "details": [{ "field": "email", "message": "must be a well-formed email address" }]
}
```

## Tests

Docker debe estar en ejecución: los tests de integración levantan PostgreSQL 18 con Testcontainers. No hace falta `.env`.

```bash
./mvnw test                                        # todos los tests
./mvnw test -Dtest=CvControllerTest                # una clase
```

**1269 tests**, 0 fallos en la última ejecución completa (alrededor de 1,5 minutos).

| Tipo | Configuración | Qué cubre |
|---|---|---|
| Unitarios | JUnit + Mockito puros, sin Spring | Servicios, validadores, mappers, adaptadores de Groq, limitadores de tasa |
| Capa web | `@WebMvcTest` + `@ImportWebSecurity` | Controladores, validación, seguridad y el contrato JSON de errores |
| Repositorio | `@JpaSliceTest` (Testcontainers) | Consultas y mapeos contra el esquema de Flyway |
| Flujo | `@FlowIntegrationTest` (Testcontainers) | Flujos HTTP de extremo a extremo por módulo |
| Contrato | `@FlowIntegrationTest` (Testcontainers) + validador de OpenAPI | Las 29 operaciones y 37 casos de error, comprobados contra `openapi.yaml` |

Los tests nunca llaman a Get on Board ni a Groq: los puertos del LLM se reemplazan por mocks o fakes, y la ingesta está desactivada en el perfil `test`.

## Autor

**Benjamín Merchán**
GitHub: [@benjamerc](https://github.com/benjamerc)

## Licencia

Este proyecto está bajo la licencia MIT. Consulta [LICENSE](LICENSE).
