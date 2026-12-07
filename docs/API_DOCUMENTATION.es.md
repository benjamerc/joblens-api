[English](API_DOCUMENTATION.md) | Español

# Documentación de la API de JobLens

| Atributo | Detalle |
|---|---|
| Proyecto | JobLens |
| Autor | Benjamín Merchán |
| Repositorio | https://github.com/benjamerc/joblens-api |

## Índice

- [0. Información general](#0-información-general)
  - [0.1 Introducción](#01-introducción)
  - [0.2 URL base y formato](#02-url-base-y-formato)
  - [0.3 Autenticación](#03-autenticación)
  - [0.4 Formato de errores](#04-formato-de-errores)
  - [0.5 Paginación](#05-paginación)
  - [0.6 Convenciones](#06-convenciones)
  - [0.7 Niveles de acceso](#07-niveles-de-acceso)
  - [0.8 Límites](#08-límites)
  - [0.9 Inicio rápido](#09-inicio-rápido)
- [1. Autenticación](#1-autenticación)
  - [1.1 Registrarse](#11-registrarse)
  - [1.2 Iniciar sesión](#12-iniciar-sesión)
  - [1.3 Renovar los tokens](#13-renovar-los-tokens)
  - [1.4 Cerrar sesión](#14-cerrar-sesión)
- [2. Usuarios](#2-usuarios)
  - [2.1 Obtener la cuenta](#21-obtener-la-cuenta)
  - [2.2 Cambiar la contraseña](#22-cambiar-la-contraseña)
  - [2.3 Eliminar la cuenta](#23-eliminar-la-cuenta)
- [3. CVs](#3-cvs)
  - [3.1 Subir un CV](#31-subir-un-cv)
  - [3.2 Listar los CVs](#32-listar-los-cvs)
  - [3.3 Obtener el archivo de un CV](#33-obtener-el-archivo-de-un-cv)
- [4. Procesos de búsqueda](#4-procesos-de-búsqueda)
  - [4.1 Crear un proceso de búsqueda](#41-crear-un-proceso-de-búsqueda)
  - [4.2 Listar los procesos de búsqueda](#42-listar-los-procesos-de-búsqueda)
  - [4.3 Obtener un proceso de búsqueda](#43-obtener-un-proceso-de-búsqueda)
  - [4.4 Actualizar un proceso de búsqueda](#44-actualizar-un-proceso-de-búsqueda)
  - [4.5 Pausar un proceso de búsqueda](#45-pausar-un-proceso-de-búsqueda)
  - [4.6 Reanudar un proceso de búsqueda](#46-reanudar-un-proceso-de-búsqueda)
  - [4.7 Asignar un CV](#47-asignar-un-cv)
  - [4.8 Asignar la configuración actual](#48-asignar-la-configuración-actual)
  - [4.9 Eliminar un proceso de búsqueda](#49-eliminar-un-proceso-de-búsqueda)
- [5. Configuraciones](#5-configuraciones)
  - [5.1 Crear una configuración](#51-crear-una-configuración)
  - [5.2 Listar las configuraciones](#52-listar-las-configuraciones)
  - [5.3 Obtener una configuración](#53-obtener-una-configuración)
- [6. Ofertas](#6-ofertas)
  - [6.1 Listar las ofertas](#61-listar-las-ofertas)
  - [6.2 Obtener una oferta](#62-obtener-una-oferta)
  - [6.3 Evaluar una oferta](#63-evaluar-una-oferta)
  - [6.4 Agregar una oferta a favoritos](#64-agregar-una-oferta-a-favoritos)
  - [6.5 Quitar una oferta de favoritos](#65-quitar-una-oferta-de-favoritos)
- [7. Análisis](#7-análisis)
  - [7.1 Listar los análisis](#71-listar-los-análisis)
  - [7.2 Analizar una oferta](#72-analizar-una-oferta)
- [Apéndice A. Modelos de datos y enums](#apéndice-a-modelos-de-datos-y-enums)
  - [A.1 Enums](#a1-enums)
  - [A.2 Objetos](#a2-objetos)
  - [A.3 Relaciones entre recursos](#a3-relaciones-entre-recursos)
- [Apéndice B. Ciclos de vida](#apéndice-b-ciclos-de-vida)
  - [B.1 Proceso de búsqueda](#b1-proceso-de-búsqueda)
  - [B.2 Oferta en un proceso de búsqueda](#b2-oferta-en-un-proceso-de-búsqueda)
- [Apéndice C. Integración con IA](#apéndice-c-integración-con-ia)
- [Apéndice D. Tabla global de errores](#apéndice-d-tabla-global-de-errores)
- [Apéndice E. Flujo de extremo a extremo](#apéndice-e-flujo-de-extremo-a-extremo)
- [Apéndice F. Historial de cambios](#apéndice-f-historial-de-cambios)

---

## 0. Información general

### 0.1 Introducción

JobLens es un backend REST para buscar trabajo. Un usuario crea procesos de búsqueda, cada uno con una configuración de búsqueda, y JobLens recopila ofertas de trabajo de Get on Board y las puntúa según esa configuración. A pedido, también genera un análisis con IA de una oferta, según la configuración activa y el CV del proceso.

### 0.2 URL base y formato

- **URL base (local):** `http://localhost:8080/api/v1`. Incluye la versión de la API. El puerto es el predeterminado de Spring Boot, porque la aplicación no configura ningún puerto. Todas las rutas de endpoints de este documento son relativas a la URL base, por ejemplo `/auth/login`.
- **`$BASE_URL` en los ejemplos con `curl`:** representa la URL base. Asígnala una vez con `export BASE_URL=http://localhost:8080/api/v1`. Para otro entorno, este valor es lo único que hay que cambiar.
- **Producción:** la API también está desplegada en `https://joblens-api-62y8.onrender.com/api/v1`. Para usarla, asígnala con `export BASE_URL=https://joblens-api-62y8.onrender.com/api/v1`.
- **Versionado:** la versión de la API es el segmento `/v1` de la URL base. No hay un header de versión.
- **Tipos de contenido:** los cuerpos de las solicitudes y de las respuestas son JSON (`application/json`), excepto en estos endpoints:
  - **Solicitudes cuyo cuerpo no es JSON:**
    - `POST /cvs`: `multipart/form-data`, con el archivo PDF en la parte llamada `file`.
  - **Respuestas cuyo cuerpo no es JSON:**
    - `GET /cvs/{publicId}`: `application/pdf`, el archivo del CV. El header `Content-Disposition` es `inline` y lleva el nombre de archivo original del CV. Para un nombre con caracteres que no son ASCII, `filename` contiene una versión en ASCII y `filename*` contiene el nombre exacto en UTF-8, por ejemplo `inline; filename="Curriculum.pdf"; filename*=UTF-8''Curr%C3%ADculum.pdf`.
  - **Respuestas exitosas sin cuerpo (solo el estado):**
    - `POST /auth/register`
    - `POST /auth/logout`
    - `PUT /users/me/password`
    - `DELETE /users/me`
    - `DELETE /search-processes/{publicId}`
    - `PUT /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite`
    - `DELETE /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite`
- **CORS:** las aplicaciones de navegador pueden llamar a la API desde los orígenes permitidos, que configura quien despliega la API. Métodos permitidos: `GET`, `POST`, `PUT`, `DELETE` y `OPTIONS`. Headers de solicitud permitidos: `Authorization` y `Content-Type`. El navegador puede leer el header de respuesta `Content-Disposition` (consulta [3.3](#33-obtener-el-archivo-de-un-cv)). Una solicitud preflight (`OPTIONS`) no necesita access token. Una solicitud desde un origen que no está permitido, sea preflight o no, recibe `403 Forbidden` con el cuerpo de texto plano `Invalid CORS request`, que no sigue el [formato de errores](#04-formato-de-errores).

### 0.3 Autenticación

JobLens usa dos tokens:

- **Access token:** un JWT (JSON Web Token: una cadena firmada). Autentica las solicitudes a los endpoints protegidos. Es válido durante **15 minutos**.
- **Refresh token:** una cadena opaca (un valor que el cliente guarda y vuelve a enviar, pero no lee). Se usa solo para obtener tokens nuevos y para cerrar sesión. Es válido durante **7 días** desde que se emite.
- **Sesión:** una sesión empieza con un inicio de sesión y la lleva un refresh token. Cada renovación reemplaza ese token por uno nuevo, y la sesión continúa. Una sesión termina con un cierre de sesión, o cuando su refresh token expira. Un usuario puede tener varias sesiones a la vez, una por cada inicio de sesión.

Flujo:

1. **Regístrate** con `POST /auth/register`.
2. **Inicia sesión** con `POST /auth/login`. La respuesta contiene ambos tokens.
3. **Llama a los endpoints protegidos** con el access token en este header:

   ```
   Authorization: Bearer {access_token}
   ```

4. **Renueva** con `POST /auth/refresh`. La renovación usa rotación: cada llamada revoca el refresh token que recibe y devuelve un access token nuevo y un refresh token nuevo. Un refresh token revocado nunca se vuelve a aceptar. Si un cliente envía uno, el servidor lo trata como una reutilización y revoca todos los refresh tokens de ese usuario, así que todas las sesiones del usuario deben iniciar sesión de nuevo. Esto también se aplica a un refresh token revocado por un cierre de sesión.
5. **Cierra sesión** con `POST /auth/logout`. Revoca el refresh token que recibe. El access token sigue siendo válido hasta que expira.

Un endpoint protegido rechaza la solicitud con [`ACCESS_TOKEN_INVALID`](#apéndice-d-tabla-global-de-errores) cuando:

- falta el header `Authorization` o no empieza con `Bearer ` (distingue mayúsculas de minúsculas);
- el access token es inválido o expiró;
- el usuario del access token ya no existe.

### 0.4 Formato de errores

Los errores devuelven este cuerpo JSON:

| Campo | Tipo | Descripción |
|---|---|---|
| `code` | string | Código de error. Consulta el [Apéndice D](#apéndice-d-tabla-global-de-errores). |
| `message` | string | Mensaje fijo en inglés del código. Nunca contiene detalles internos. |
| `path` | string | Ruta de la solicitud, incluida la ruta base `/api/v1`. |
| `timestamp` | string | Momento del error. |
| `details` | array | Presente solo para `VALIDATION_ERROR`. Una entrada por cada regla incumplida, cada una con `field` (string) y `message` (string). Un campo puede aparecer más de una vez. |

Ejemplo (`POST /auth/login` con un email inválido):

```json
{
  "code": "VALIDATION_ERROR",
  "message": "Validation failed for the request",
  "path": "/api/v1/auth/login",
  "timestamp": "2026-12-03T14:05:09.123456Z",
  "details": [
    {
      "field": "email",
      "message": "must be a well-formed email address"
    }
  ]
}
```

Las tablas de errores de cada endpoint enumeran solo los errores propios de ese endpoint. Los errores que pueden ocurrir en cualquier endpoint de un grupo se enumeran una sola vez, en el Apéndice D, con su alcance en la columna 'Se aplica a'.

### 0.5 Paginación

Solo el listado de ofertas de un proceso de búsqueda (`GET /search-processes/{searchProcessPublicId}/offers`) está paginado.

Parámetros de consulta:

| Nombre | Tipo | Obligatorio | Valor por defecto | Descripción |
|---|---|---|---|---|
| `page` | integer | No | `0` | Número de página, empezando en 0. Mínimo `0`. |
| `size` | integer | No | `20` | Tamaño de página. Mínimo `1`, máximo `100`. |
| `sort` | string | No | `receivedAt,desc` | Formato `<field>[,<direction>]`. Campos (distinguen mayúsculas de minúsculas): `receivedAt`, `publicationDate`, `score`. Dirección: `asc` o `desc` (no distingue mayúsculas de minúsculas), por defecto `desc`. |

Los empates se resuelven primero por `receivedAt` descendente (salvo que sea el campo de ordenamiento) y luego por un orden interno fijo, sea cual sea la dirección pedida. Así, el orden siempre queda completamente determinado.

Estructura de la respuesta:

| Campo | Tipo | Descripción |
|---|---|---|
| `content` | array | Elementos de esta página. |
| `page` | integer | Número de página pedido, empezando en 0. |
| `size` | integer | Tamaño de página pedido. La última página puede tener menos elementos. |
| `totalElements` | integer | Cantidad de elementos de todo el listado. |
| `totalPages` | integer | Cantidad de páginas de todo el listado. |

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

### 0.6 Convenciones

- **Fecha y hora:** los timestamps son cadenas ISO-8601 en UTC, por ejemplo `2026-12-03T14:05:09.123456Z`. La fracción de segundos puede no estar.
- **IDs:** la API identifica cada recurso por su `publicId`, un UUID (identificador único universal) enviado como string, por ejemplo `8b1f3c2e-5d4a-4e7b-9c6f-2a1d0e9b7c34`. Un campo que referencia a otro recurso termina en `PublicId`, por ejemplo `cvPublicId`.
- **Longitud de texto:** los límites expresados en caracteres (no los expresados en bytes) cuentan unidades de código UTF-16, así que un carácter fuera del plano multilingüe básico, por ejemplo un emoji, cuenta como 2.
- **Métodos HTTP:**
  - `GET` lee.
  - `POST` crea un recurso o ejecuta una acción, por ejemplo `POST /search-processes/{publicId}/pause`.
  - `PUT` actualiza un recurso o asigna un valor, por ejemplo `PUT /search-processes/{publicId}/cv/{cvPublicId}`.
  - `DELETE` elimina un recurso o quita un valor, por ejemplo `DELETE /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite`.

### 0.7 Niveles de acceso

- **Público:** todos los endpoints bajo `/auth/`. Estos endpoints no necesitan access token.
- **Autenticado:** todos los demás endpoints. Estos endpoints necesitan un access token (consulta [0.3](#03-autenticación)).

Reglas de propiedad:

- Un usuario ve y cambia solo sus propios datos.
- Los CVs y los procesos de búsqueda se buscan por `publicId` junto con el usuario autenticado. A las configuraciones, las ofertas y los análisis siempre se llega a través de un proceso de búsqueda de ese usuario.
- Un CV asignado a un proceso de búsqueda debe pertenecer al mismo usuario. Una configuración asignada como actual debe pertenecer al mismo proceso de búsqueda.
- Un recurso que pertenece a otro usuario devuelve el mismo error de no encontrado que un recurso que no existe.

### 0.8 Límites

| Límite | Valor | Se aplica a |
|---|---|---|
| Tamaño del archivo del CV | 3 MB | `POST /cvs` |
| Tamaño de la solicitud de subida | 4 MB | `POST /cvs` |
| Longitud del nombre de archivo del CV | 255 caracteres | `POST /cvs` |
| Páginas del CV | 10 | `POST /cvs` |
| Texto extraído de un CV | 20000 caracteres | `POST /cvs` |
| CVs por usuario | 10 | `POST /cvs` |
| Procesos de búsqueda por usuario | 5 | `POST /search-processes` |
| Evaluaciones manuales por usuario | 20 por ventana móvil de 24 horas | `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/evaluations` |
| Análisis por usuario | 10 por ventana móvil de 24 horas | `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses` |
| Ingestas inmediatas por usuario | 5 por ventana móvil de 24 horas | Ingesta iniciada por la primera configuración de un proceso de búsqueda (consulta el [Apéndice B](#apéndice-b-ciclos-de-vida)) |
| Ofertas enviadas a la IA por ejecución de la ingesta | 20 por proceso de búsqueda | Ingesta (consulta el [Apéndice B](#apéndice-b-ciclos-de-vida)) |
| Descripción de la oferta enviada a la IA | Primeros 6000 caracteres | Ingesta, evaluación manual y análisis (consulta el [Apéndice C](#apéndice-c-integración-con-ia)) |
| Texto del CV enviado a la IA | Primeros 8000 caracteres | Análisis (consulta el [Apéndice C](#apéndice-c-integración-con-ia)) |
| Retención de ofertas | 365 días | Limpieza de ofertas (consulta el [Apéndice B](#apéndice-b-ciclos-de-vida)) |

Los límites del tamaño de página están en [0.5](#05-paginación). Las reglas de validación de los campos están en la tabla del cuerpo de la solicitud de cada endpoint.

Cómo se cuentan los límites:

- **Conteos por usuario (CVs, procesos de búsqueda):** el servidor cuenta lo que el usuario tiene guardado. Eliminar un proceso de búsqueda libera un lugar.
- **Ventana móvil de 24 horas:** la ventana se desplaza con el tiempo. Cada solicitud contada deja de contar exactamente 24 horas después de que se contó. Una solicitud nueva se permite mientras el usuario tenga menos solicitudes contadas que el límite en las últimas 24 horas. Nada se reinicia a una hora fija del día.
- **Solo en memoria:** los tres contadores de 24 horas existen solo en la memoria del servidor en ejecución. Un reinicio del servidor los borra, y cada instancia del servidor tiene sus propios contadores.
- **Evaluaciones manuales y análisis:** una solicitud cuenta solo después de pasar todas las demás verificaciones del endpoint, justo antes de la llamada a la IA. Cuenta aunque la llamada a la IA falle después. Una solicitud rechazada por superar el límite no cuenta.
- **Ingestas inmediatas:** una ejecución cuenta solo cuando está a punto de obtener ofertas (consulta el [Apéndice B](#apéndice-b-ciclos-de-vida)). Cuenta aunque la obtención o la puntuación fallen después. Por encima del límite, la ejecución se omite. La ingesta periódica igual procesa el proceso de búsqueda.

### 0.9 Inicio rápido

1. Regístrate:

   ```bash
   curl -X POST $BASE_URL/auth/register \
     -H "Content-Type: application/json" \
     -d '{"email": "john.doe@example.com", "password": "S3cure-Passw0rd"}'
   ```

2. Inicia sesión y copia `accessToken` de la respuesta:

   ```bash
   curl -X POST $BASE_URL/auth/login \
     -H "Content-Type: application/json" \
     -d '{"email": "john.doe@example.com", "password": "S3cure-Passw0rd"}'
   ```

3. Haz la primera llamada autenticada:

   ```bash
   curl -X GET $BASE_URL/users/me \
     -H "Authorization: Bearer {access_token}"
   ```

---

## 1. Autenticación

### 1.1 Registrarse

| Atributo | Detalle |
|---|---|
| URL | `/auth/register` |
| Método | `POST` |
| Descripción | Crea una cuenta de usuario con un email y una contraseña. |
| Acceso | Público |
| Headers | `Content-Type: application/json` |

#### Cuerpo de la solicitud

| Campo | Tipo | Obligatorio | Validación | Ejemplo |
|---|---|---|---|---|
| `email` | string | Sí | No en blanco; dirección de email bien formada; como máximo 255 caracteres | `"john.doe@example.com"` |
| `password` | string | Sí | No en blanco; al menos 8 caracteres; como máximo 72 bytes en UTF-8 | `"S3cure-Passw0rd"` |

```json
{
  "email": "john.doe@example.com",
  "password": "S3cure-Passw0rd"
}
```

#### Respuesta `201 Created`

Sin cuerpo de respuesta.

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `email` o `password` incumple una regla de la columna Validación del cuerpo de la solicitud. |
| 409 | `EMAIL_ALREADY_EXISTS` | Ya existe una cuenta con este email. |

#### Ejemplo con curl

```bash
curl -X POST $BASE_URL/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email": "john.doe@example.com", "password": "S3cure-Passw0rd"}'
```

#### Notas

- El servidor guarda `email` en minúsculas, así que `John.Doe@example.com` y `john.doe@example.com` son la misma cuenta: registrar la segunda devuelve `EMAIL_ALREADY_EXISTS`.

### 1.2 Iniciar sesión

| Atributo | Detalle |
|---|---|
| URL | `/auth/login` |
| Método | `POST` |
| Descripción | Autentica a un usuario por email y contraseña y devuelve un access token nuevo y un refresh token nuevo. |
| Acceso | Público |
| Headers | `Content-Type: application/json` |

#### Cuerpo de la solicitud

| Campo | Tipo | Obligatorio | Validación | Ejemplo |
|---|---|---|---|---|
| `email` | string | Sí | No en blanco; dirección de email bien formada; como máximo 255 caracteres | `"john.doe@example.com"` |
| `password` | string | Sí | No en blanco; como máximo 72 bytes en UTF-8 | `"S3cure-Passw0rd"` |

```json
{
  "email": "john.doe@example.com",
  "password": "S3cure-Passw0rd"
}
```

#### Respuesta `200 OK`

Devuelve un `AuthResponse` (consulta [A.2](#authresponse)).

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9.eyJpc3MiOiJqb2JsZW5zIiwic3ViIjoiOGIxZjNjMmUtNWQ0YS00ZTdiLTljNmYtMmExZDBlOWI3YzM0IiwiaWF0IjoxNzk2MzA2NDAwLCJleHAiOjE3OTYzMDczMDB9.Xq2mV9cN4rT7yH1kL8pZ3wB6sD0fJ5gA2eU7iO4nR1c",
  "refreshToken": "q3Zr8YkT1mVbN0xWcH5sLpE2uJ9aFgD7iRoK4tSyX6w",
  "expiresInSeconds": 900
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `email` o `password` incumple una regla de la columna Validación del cuerpo de la solicitud. |
| 401 | `INVALID_CREDENTIALS` | Ninguna cuenta tiene este email, o la contraseña es incorrecta. Ambos casos devuelven la misma respuesta. |

#### Ejemplo con curl

```bash
curl -X POST $BASE_URL/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email": "john.doe@example.com", "password": "S3cure-Passw0rd"}'
```

#### Notas

- La coincidencia del email no distingue mayúsculas de minúsculas: `John.Doe@example.com` inicia sesión en la cuenta registrada como `john.doe@example.com`.
- Un inicio de sesión exitoso no revoca los refresh tokens anteriores del usuario: inicia una sesión nueva (consulta [0.3](#03-autenticación)).

### 1.3 Renovar los tokens

| Atributo | Detalle |
|---|---|
| URL | `/auth/refresh` |
| Método | `POST` |
| Descripción | Intercambia un refresh token por un access token nuevo y un refresh token nuevo (consulta [0.3](#03-autenticación)). |
| Acceso | Público |
| Headers | `Content-Type: application/json` |

#### Cuerpo de la solicitud

Cuerpo de la solicitud: `RefreshTokenRequest` (consulta [A.2](#refreshtokenrequest)).

```json
{
  "refreshToken": "q3Zr8YkT1mVbN0xWcH5sLpE2uJ9aFgD7iRoK4tSyX6w"
}
```

#### Respuesta `200 OK`

Devuelve un `AuthResponse` (consulta [A.2](#authresponse)).

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9.eyJpc3MiOiJqb2JsZW5zIiwic3ViIjoiOGIxZjNjMmUtNWQ0YS00ZTdiLTljNmYtMmExZDBlOWI3YzM0IiwiaWF0IjoxNzk2MzA3MDAwLCJleHAiOjE3OTYzMDc5MDB9.6tPi20BYwEpp_tXtETWlzQ90S1NYnSZbz2YXfUTHUZQ",
  "refreshToken": "hv5uld-dljPKD5CvFwFPoV8F-H1TzTjmw3syLkbvMOk",
  "expiresInSeconds": 900
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `refreshToken` falta o está en blanco. |
| 401 | `REFRESH_TOKEN_INVALID` | El refresh token nunca se emitió, expiró o ya fue revocado. Para el efecto de un token revocado, consulta [0.3](#03-autenticación). |

#### Ejemplo con curl

```bash
curl -X POST $BASE_URL/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{"refreshToken": "q3Zr8YkT1mVbN0xWcH5sLpE2uJ9aFgD7iRoK4tSyX6w"}'
```

### 1.4 Cerrar sesión

| Atributo | Detalle |
|---|---|
| URL | `/auth/logout` |
| Método | `POST` |
| Descripción | Revoca un refresh token, lo que termina su sesión (consulta [0.3](#03-autenticación)). |
| Acceso | Público |
| Headers | `Content-Type: application/json` |

#### Cuerpo de la solicitud

Cuerpo de la solicitud: `RefreshTokenRequest` (consulta [A.2](#refreshtokenrequest)).

```json
{
  "refreshToken": "hv5uld-dljPKD5CvFwFPoV8F-H1TzTjmw3syLkbvMOk"
}
```

#### Respuesta `204 No Content`

Sin cuerpo de respuesta.

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `refreshToken` falta o está en blanco. |

#### Ejemplo con curl

```bash
curl -X POST $BASE_URL/auth/logout \
  -H "Content-Type: application/json" \
  -d '{"refreshToken": "hv5uld-dljPKD5CvFwFPoV8F-H1TzTjmw3syLkbvMOk"}'
```

#### Notas

- La solicitud tiene éxito incluso cuando el refresh token nunca se emitió, expiró o ya fue revocado. A diferencia de [1.3](#13-renovar-los-tokens), un token ya revocado no revoca los demás refresh tokens del usuario.

---

## 2. Usuarios

### 2.1 Obtener la cuenta

| Atributo | Detalle |
|---|---|
| URL | `/users/me` |
| Método | `GET` |
| Descripción | Devuelve la cuenta del usuario autenticado. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Respuesta `200 OK`

Devuelve un `UserResponse` (consulta [A.2](#userresponse)).

```json
{
  "publicId": "8b1f3c2e-5d4a-4e7b-9c6f-2a1d0e9b7c34",
  "email": "john.doe@example.com",
  "createdAt": "2026-12-03T13:55:12.345678Z",
  "updatedAt": "2026-12-03T13:55:12.345678Z"
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `USER_NOT_FOUND` | La cuenta se eliminó mientras se procesaba la solicitud. |

#### Ejemplo con curl

```bash
curl -X GET $BASE_URL/users/me \
  -H "Authorization: Bearer {access_token}"
```

### 2.2 Cambiar la contraseña

| Atributo | Detalle |
|---|---|
| URL | `/users/me/password` |
| Método | `PUT` |
| Descripción | Reemplaza la contraseña del usuario autenticado, después de verificar la actual. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}`, `Content-Type: application/json` |

#### Cuerpo de la solicitud

| Campo | Tipo | Obligatorio | Validación | Ejemplo |
|---|---|---|---|---|
| `currentPassword` | string | Sí | No en blanco; como máximo 72 bytes en UTF-8 | `"S3cure-Passw0rd"` |
| `newPassword` | string | Sí | No en blanco; al menos 8 caracteres; como máximo 72 bytes en UTF-8 | `"N3w-S3cure-Passw0rd"` |

```json
{
  "currentPassword": "S3cure-Passw0rd",
  "newPassword": "N3w-S3cure-Passw0rd"
}
```

#### Respuesta `204 No Content`

Sin cuerpo de respuesta.

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `currentPassword` o `newPassword` incumple una regla de la columna Validación del cuerpo de la solicitud. |
| 400 | `INVALID_CURRENT_PASSWORD` | `currentPassword` no es la contraseña de la cuenta. |
| 400 | `NEW_PASSWORD_SAME_AS_CURRENT` | `currentPassword` es correcta y `newPassword` es exactamente la misma cadena. |
| 404 | `USER_NOT_FOUND` | La cuenta se eliminó mientras se procesaba la solicitud. |

#### Ejemplo con curl

```bash
curl -X PUT $BASE_URL/users/me/password \
  -H "Authorization: Bearer {access_token}" \
  -H "Content-Type: application/json" \
  -d '{"currentPassword": "S3cure-Passw0rd", "newPassword": "N3w-S3cure-Passw0rd"}'
```

#### Notas

- Un cambio exitoso revoca todos los refresh tokens del usuario, así que todas las sesiones terminan, incluida la que hizo la solicitud (consulta [0.3](#03-autenticación)).
- Los access tokens emitidos antes del cambio siguen siendo válidos hasta que expiran.

### 2.3 Eliminar la cuenta

| Atributo | Detalle |
|---|---|
| URL | `/users/me` |
| Método | `DELETE` |
| Descripción | Elimina la cuenta del usuario autenticado y todos sus datos, después de verificar su contraseña. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}`, `Content-Type: application/json` |

#### Cuerpo de la solicitud

| Campo | Tipo | Obligatorio | Validación | Ejemplo |
|---|---|---|---|---|
| `password` | string | Sí | No en blanco; como máximo 72 bytes en UTF-8 | `"N3w-S3cure-Passw0rd"` |

```json
{
  "password": "N3w-S3cure-Passw0rd"
}
```

#### Respuesta `204 No Content`

Sin cuerpo de respuesta.

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `password` incumple una regla de la columna Validación del cuerpo de la solicitud. |
| 400 | `INVALID_CURRENT_PASSWORD` | `password` no es la contraseña de la cuenta. No se elimina nada. |
| 404 | `USER_NOT_FOUND` | La cuenta se eliminó mientras se procesaba la solicitud. |

#### Ejemplo con curl

```bash
curl -X DELETE $BASE_URL/users/me \
  -H "Authorization: Bearer {access_token}" \
  -H "Content-Type: application/json" \
  -d '{"password": "N3w-S3cure-Passw0rd"}'
```

#### Notas

- Lo que se borra con la eliminación se enumera en [A.3](#a3-relaciones-entre-recursos). Después, todos los access tokens del usuario se rechazan (consulta [0.3](#03-autenticación)).

## 3. CVs

### 3.1 Subir un CV

| Atributo | Detalle |
|---|---|
| URL | `/cvs` |
| Método | `POST` |
| Descripción | Guarda un archivo PDF como un CV nuevo del usuario autenticado. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}`, `Content-Type: multipart/form-data` |

#### Cuerpo de la solicitud

| Parte | Tipo | Obligatorio | Validación | Ejemplo |
|---|---|---|---|---|
| `file` | file | Sí | Un archivo PDF con nombre de archivo. Límites de tamaño, longitud del nombre, páginas y texto: consulta [0.8](#08-límites) | `john-doe-cv.pdf` |

#### Respuesta `201 Created`

Devuelve un `CvResponse` (consulta [A.2](#cvresponse)).

```json
{
  "publicId": "3f6c9a1e-7b2d-4c8e-9a5f-1d2e3b4c5a69",
  "fileName": "john-doe-cv.pdf",
  "createdAt": "2026-12-03T14:02:31.482915Z"
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 400 | `CV_FILE_EMPTY` | El archivo no tiene contenido. |
| 400 | `CV_FILE_NAME_INVALID` | El archivo no tiene nombre, o su nombre está en blanco o es más largo de lo permitido. |
| 400 | `CV_FILE_INVALID_FORMAT` | El archivo no empieza con la firma de PDF (`%PDF-`), o no se puede analizar como PDF. |
| 400 | `CV_FILE_ENCRYPTED` | El PDF necesita una contraseña para abrirse. |
| 400 | `CV_FILE_PAGE_COUNT_EXCEEDED` | El PDF tiene más páginas de las permitidas. |
| 400 | `CV_FILE_WITHOUT_TEXT` | El texto extraído del PDF está vacío o es solo espacio en blanco. |
| 400 | `CV_FILE_TEXT_LENGTH_EXCEEDED` | El texto extraído del PDF, sin los espacios en blanco iniciales ni finales, es más largo de lo permitido. |
| 409 | `CV_LIMIT_EXCEEDED` | El usuario ya tiene la cantidad máxima de CVs. |

#### Ejemplo con curl

```bash
curl -X POST $BASE_URL/cvs \
  -H "Authorization: Bearer {access_token}" \
  -F "file=@john-doe-cv.pdf"
```

#### Notas

- El servidor verifica el contenido del archivo. No verifica el tipo de contenido de la parte ni la extensión del nombre de archivo.
- Cada subida crea un CV nuevo, aunque el mismo archivo se haya subido antes.

### 3.2 Listar los CVs

| Atributo | Detalle |
|---|---|
| URL | `/cvs` |
| Método | `GET` |
| Descripción | Devuelve todos los CVs del usuario autenticado, del más reciente al más antiguo. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Respuesta `200 OK`

Devuelve un array de `CvResponse` (consulta [A.2](#cvresponse)). El array está vacío cuando el usuario no tiene CVs.

```json
[
  {
    "publicId": "3f6c9a1e-7b2d-4c8e-9a5f-1d2e3b4c5a69",
    "fileName": "john-doe-cv.pdf",
    "createdAt": "2026-12-03T14:02:31.482915Z"
  }
]
```

#### Ejemplo con curl

```bash
curl -X GET $BASE_URL/cvs \
  -H "Authorization: Bearer {access_token}"
```

### 3.3 Obtener el archivo de un CV

| Atributo | Detalle |
|---|---|
| URL | `/cvs/{publicId}` |
| Método | `GET` |
| Descripción | Devuelve el archivo PDF de un CV del usuario autenticado. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `publicId` | string (UUID) | Identificador del CV, tomado de un `CvResponse`. |

#### Respuesta `200 OK`

El cuerpo es el archivo PDF, byte por byte tal como se subió. Para los headers `Content-Type` y `Content-Disposition`, consulta [0.2](#02-url-base-y-formato).

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `CV_NOT_FOUND` | Ningún CV del usuario autenticado tiene este `publicId` (consulta [0.7](#07-niveles-de-acceso)). |

#### Ejemplo con curl

```bash
curl -X GET $BASE_URL/cvs/3f6c9a1e-7b2d-4c8e-9a5f-1d2e3b4c5a69 \
  -H "Authorization: Bearer {access_token}" \
  -o john-doe-cv.pdf
```

## 4. Procesos de búsqueda

### 4.1 Crear un proceso de búsqueda

| Atributo | Detalle |
|---|---|
| URL | `/search-processes` |
| Método | `POST` |
| Descripción | Crea un proceso de búsqueda para el usuario autenticado. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}`, `Content-Type: application/json` |

#### Cuerpo de la solicitud

| Campo | Tipo | Obligatorio | Validación | Ejemplo |
|---|---|---|---|---|
| `name` | string | Sí | No en blanco; como máximo 255 caracteres, contando los espacios en blanco iniciales y finales | `"Backend jobs"` |
| `description` | string | No | Como máximo 2000 caracteres, contando los espacios en blanco iniciales y finales | `"Java backend roles in Madrid"` |

```json
{
  "name": "Backend jobs",
  "description": "Java backend roles in Madrid"
}
```

#### Respuesta `201 Created`

Devuelve un `SearchProcessResponse` (consulta [A.2](#searchprocessresponse)).

```json
{
  "publicId": "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d",
  "name": "Backend jobs",
  "description": "Java backend roles in Madrid",
  "status": "ACTIVE",
  "currentConfigurationPublicId": null,
  "cvPublicId": null,
  "createdAt": "2026-12-03T14:10:27.615204Z",
  "updatedAt": "2026-12-03T14:10:27.615204Z"
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `name` o `description` incumple una regla de la columna Validación del cuerpo de la solicitud. |
| 409 | `SEARCH_PROCESS_LIMIT_REACHED` | El usuario ya tiene la cantidad máxima de procesos de búsqueda. |

#### Ejemplo con curl

```bash
curl -X POST $BASE_URL/search-processes \
  -H "Authorization: Bearer {access_token}" \
  -H "Content-Type: application/json" \
  -d '{"name": "Backend jobs", "description": "Java backend roles in Madrid"}'
```

### 4.2 Listar los procesos de búsqueda

| Atributo | Detalle |
|---|---|
| URL | `/search-processes` |
| Método | `GET` |
| Descripción | Devuelve todos los procesos de búsqueda del usuario autenticado, del más reciente al más antiguo. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Respuesta `200 OK`

Devuelve un array de `SearchProcessResponse` (consulta [A.2](#searchprocessresponse)). El array está vacío cuando el usuario no tiene procesos de búsqueda.

```json
[
  {
    "publicId": "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d",
    "name": "Backend jobs",
    "description": "Java backend roles in Madrid",
    "status": "ACTIVE",
    "currentConfigurationPublicId": null,
    "cvPublicId": null,
    "createdAt": "2026-12-03T14:10:27.615204Z",
    "updatedAt": "2026-12-03T14:10:27.615204Z"
  }
]
```

#### Ejemplo con curl

```bash
curl -X GET $BASE_URL/search-processes \
  -H "Authorization: Bearer {access_token}"
```

### 4.3 Obtener un proceso de búsqueda

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{publicId}` |
| Método | `GET` |
| Descripción | Devuelve un proceso de búsqueda del usuario autenticado. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `publicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |

#### Respuesta `200 OK`

Devuelve un `SearchProcessResponse` (consulta [A.2](#searchprocessresponse)).

```json
{
  "publicId": "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d",
  "name": "Backend jobs",
  "description": "Java backend roles in Madrid",
  "status": "ACTIVE",
  "currentConfigurationPublicId": null,
  "cvPublicId": null,
  "createdAt": "2026-12-03T14:10:27.615204Z",
  "updatedAt": "2026-12-03T14:10:27.615204Z"
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `publicId` (consulta [0.7](#07-niveles-de-acceso)). |

#### Ejemplo con curl

```bash
curl -X GET $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d \
  -H "Authorization: Bearer {access_token}"
```

### 4.4 Actualizar un proceso de búsqueda

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{publicId}` |
| Método | `PUT` |
| Descripción | Reemplaza el nombre y la descripción de un proceso de búsqueda del usuario autenticado. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}`, `Content-Type: application/json` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `publicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |

#### Cuerpo de la solicitud

| Campo | Tipo | Obligatorio | Validación | Ejemplo |
|---|---|---|---|---|
| `name` | string | Sí | No en blanco; como máximo 255 caracteres, contando los espacios en blanco iniciales y finales | `"Java backend jobs"` |
| `description` | string | No | Como máximo 2000 caracteres, contando los espacios en blanco iniciales y finales | `"Java backend roles in Madrid or remote"` |

```json
{
  "name": "Java backend jobs",
  "description": "Java backend roles in Madrid or remote"
}
```

#### Respuesta `200 OK`

Devuelve un `SearchProcessResponse` (consulta [A.2](#searchprocessresponse)).

```json
{
  "publicId": "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d",
  "name": "Java backend jobs",
  "description": "Java backend roles in Madrid or remote",
  "status": "ACTIVE",
  "currentConfigurationPublicId": null,
  "cvPublicId": null,
  "createdAt": "2026-12-03T14:10:27.615204Z",
  "updatedAt": "2026-12-03T14:12:48.204731Z"
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `name` o `description` incumple una regla de la columna Validación del cuerpo de la solicitud. |
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `publicId` (consulta [0.7](#07-niveles-de-acceso)). |

#### Ejemplo con curl

```bash
curl -X PUT $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d \
  -H "Authorization: Bearer {access_token}" \
  -H "Content-Type: application/json" \
  -d '{"name": "Java backend jobs", "description": "Java backend roles in Madrid or remote"}'
```

#### Notas

- Se reemplazan ambos campos. Omitir `description`, o enviarlo como `null`, quita la descripción actual.

### 4.5 Pausar un proceso de búsqueda

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{publicId}/pause` |
| Método | `POST` |
| Descripción | Cambia el estado de un proceso de búsqueda del usuario autenticado a `PAUSED`. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `publicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |

#### Respuesta `200 OK`

Devuelve un `SearchProcessResponse` (consulta [A.2](#searchprocessresponse)).

```json
{
  "publicId": "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d",
  "name": "Java backend jobs",
  "description": "Java backend roles in Madrid or remote",
  "status": "PAUSED",
  "currentConfigurationPublicId": null,
  "cvPublicId": null,
  "createdAt": "2026-12-03T14:10:27.615204Z",
  "updatedAt": "2026-12-03T14:15:03.918462Z"
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `publicId` (consulta [0.7](#07-niveles-de-acceso)). |

#### Ejemplo con curl

```bash
curl -X POST $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/pause \
  -H "Authorization: Bearer {access_token}"
```

### 4.6 Reanudar un proceso de búsqueda

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{publicId}/resume` |
| Método | `POST` |
| Descripción | Cambia el estado de un proceso de búsqueda del usuario autenticado a `ACTIVE`. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `publicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |

#### Respuesta `200 OK`

Devuelve un `SearchProcessResponse` (consulta [A.2](#searchprocessresponse)).

```json
{
  "publicId": "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d",
  "name": "Java backend jobs",
  "description": "Java backend roles in Madrid or remote",
  "status": "ACTIVE",
  "currentConfigurationPublicId": null,
  "cvPublicId": null,
  "createdAt": "2026-12-03T14:10:27.615204Z",
  "updatedAt": "2026-12-03T14:16:41.327590Z"
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `publicId` (consulta [0.7](#07-niveles-de-acceso)). |

#### Ejemplo con curl

```bash
curl -X POST $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/resume \
  -H "Authorization: Bearer {access_token}"
```

### 4.7 Asignar un CV

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{publicId}/cv/{cvPublicId}` |
| Método | `PUT` |
| Descripción | Asigna un CV del usuario autenticado a uno de sus procesos de búsqueda. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `publicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |
| `cvPublicId` | string (UUID) | Identificador del CV, tomado de un `CvResponse`. |

#### Respuesta `200 OK`

Devuelve un `SearchProcessResponse` (consulta [A.2](#searchprocessresponse)).

```json
{
  "publicId": "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d",
  "name": "Java backend jobs",
  "description": "Java backend roles in Madrid or remote",
  "status": "ACTIVE",
  "currentConfigurationPublicId": null,
  "cvPublicId": "3f6c9a1e-7b2d-4c8e-9a5f-1d2e3b4c5a69",
  "createdAt": "2026-12-03T14:10:27.615204Z",
  "updatedAt": "2026-12-03T14:18:12.740395Z"
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `publicId` (consulta [0.7](#07-niveles-de-acceso)). |
| 404 | `CV_NOT_FOUND` | Ningún CV del usuario autenticado tiene este `cvPublicId` (consulta [0.7](#07-niveles-de-acceso)). |

#### Ejemplo con curl

```bash
curl -X PUT $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/cv/3f6c9a1e-7b2d-4c8e-9a5f-1d2e3b4c5a69 \
  -H "Authorization: Bearer {access_token}"
```

### 4.8 Asignar la configuración actual

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{publicId}/configuration/{configurationPublicId}` |
| Método | `PUT` |
| Descripción | Asigna la configuración actual de un proceso de búsqueda del usuario autenticado. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `publicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |
| `configurationPublicId` | string (UUID) | Identificador de la configuración, tomado de un `ConfigurationResponse`. |

#### Respuesta `200 OK`

Devuelve un `SearchProcessResponse` (consulta [A.2](#searchprocessresponse)).

```json
{
  "publicId": "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d",
  "name": "Java backend jobs",
  "description": "Java backend roles in Madrid or remote",
  "status": "ACTIVE",
  "currentConfigurationPublicId": "c4e2a7b9-1f3d-4b6a-8e5c-2d9f7a1b3c58",
  "cvPublicId": "3f6c9a1e-7b2d-4c8e-9a5f-1d2e3b4c5a69",
  "createdAt": "2026-12-03T14:10:27.615204Z",
  "updatedAt": "2026-12-03T14:20:36.159827Z"
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `publicId` (consulta [0.7](#07-niveles-de-acceso)). |
| 404 | `CONFIGURATION_NOT_FOUND` | Ninguna configuración de este proceso de búsqueda tiene este `configurationPublicId` (consulta [0.7](#07-niveles-de-acceso)). |

#### Ejemplo con curl

```bash
curl -X PUT $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/configuration/c4e2a7b9-1f3d-4b6a-8e5c-2d9f7a1b3c58 \
  -H "Authorization: Bearer {access_token}"
```

#### Notas

- Asignar la primera configuración de un proceso inicia una ejecución inmediata de la ingesta (consulta [Ingesta](#ingesta)).

### 4.9 Eliminar un proceso de búsqueda

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{publicId}` |
| Método | `DELETE` |
| Descripción | Elimina un proceso de búsqueda del usuario autenticado y sus datos. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `publicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |

#### Respuesta `204 No Content`

Sin cuerpo de respuesta.

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `publicId` (consulta [0.7](#07-niveles-de-acceso)). |

#### Ejemplo con curl

```bash
curl -X DELETE $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d \
  -H "Authorization: Bearer {access_token}"
```

#### Notas

- Lo que se borra con la eliminación se enumera en [A.3](#a3-relaciones-entre-recursos).

## 5. Configuraciones

### 5.1 Crear una configuración

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/configurations` |
| Método | `POST` |
| Descripción | Crea una configuración en un proceso de búsqueda del usuario autenticado. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}`, `Content-Type: application/json` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |

#### Cuerpo de la solicitud

| Campo | Tipo | Obligatorio | Validación | Ejemplo |
|---|---|---|---|---|
| `name` | string | Sí | No en blanco; como máximo 255 caracteres, contando los espacios en blanco iniciales y finales | `"Java backend in Madrid"` |
| `description` | string | No | Como máximo 2000 caracteres, contando los espacios en blanco iniciales y finales | `"Mid-level backend roles with Java"` |
| `jobPosition` | string | Sí | No en blanco; como máximo 255 caracteres, contando los espacios en blanco iniciales y finales | `"Backend developer"` |
| `excludedKeywords` | string | No | Elementos separados por comas; como máximo 2000 caracteres, contando los espacios en blanco iniciales y finales | `"PHP, .NET"` |
| `technologies` | string | No | Elementos separados por comas; como máximo 2000 caracteres, contando los espacios en blanco iniciales y finales | `"Java, Spring Boot, PostgreSQL"` |
| `experience` | string | No | Como máximo 100 caracteres, contando los espacios en blanco iniciales y finales | `"3 years"` |
| `location` | string | No | Como máximo 255 caracteres, contando los espacios en blanco iniciales y finales | `"Madrid, Spain"` |
| `workMode` | string | No | Un valor de [Modalidad de trabajo de la configuración](#modalidad-de-trabajo-de-la-configuración) | `"HYBRID"` |

```json
{
  "name": "Java backend in Madrid",
  "description": "Mid-level backend roles with Java",
  "jobPosition": "Backend developer",
  "excludedKeywords": "PHP, .NET",
  "technologies": "Java, Spring Boot, PostgreSQL",
  "experience": "3 years",
  "location": "Madrid, Spain",
  "workMode": "HYBRID"
}
```

#### Respuesta `201 Created`

Devuelve un `ConfigurationResponse` (consulta [A.2](#configurationresponse)).

```json
{
  "publicId": "c4e2a7b9-1f3d-4b6a-8e5c-2d9f7a1b3c58",
  "name": "Java backend in Madrid",
  "description": "Mid-level backend roles with Java",
  "jobPosition": "Backend developer",
  "excludedKeywords": "PHP, .NET",
  "technologies": "Java, Spring Boot, PostgreSQL",
  "experience": "3 years",
  "location": "Madrid, Spain",
  "workMode": "HYBRID",
  "createdAt": "2026-12-03T14:19:27.583041Z"
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Un campo incumple una regla de la columna Validación del cuerpo de la solicitud. |
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `searchProcessPublicId` (consulta [0.7](#07-niveles-de-acceso)). |

#### Ejemplo con curl

```bash
curl -X POST $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/configurations \
  -H "Authorization: Bearer {access_token}" \
  -H "Content-Type: application/json" \
  -d '{"name": "Java backend in Madrid", "description": "Mid-level backend roles with Java", "jobPosition": "Backend developer", "excludedKeywords": "PHP, .NET", "technologies": "Java, Spring Boot, PostgreSQL", "experience": "3 years", "location": "Madrid, Spain", "workMode": "HYBRID"}'
```

#### Notas

- La configuración nueva no se convierte en la configuración actual del proceso de búsqueda; consulta [4.8](#48-asignar-la-configuración-actual).

### 5.2 Listar las configuraciones

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/configurations` |
| Método | `GET` |
| Descripción | Devuelve todas las configuraciones de un proceso de búsqueda del usuario autenticado, de la más reciente a la más antigua. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |

#### Respuesta `200 OK`

Devuelve un array de `ConfigurationResponse` (consulta [A.2](#configurationresponse)). El array está vacío cuando el proceso de búsqueda no tiene configuraciones.

```json
[
  {
    "publicId": "c4e2a7b9-1f3d-4b6a-8e5c-2d9f7a1b3c58",
    "name": "Java backend in Madrid",
    "description": "Mid-level backend roles with Java",
    "jobPosition": "Backend developer",
    "excludedKeywords": "PHP, .NET",
    "technologies": "Java, Spring Boot, PostgreSQL",
    "experience": "3 years",
    "location": "Madrid, Spain",
    "workMode": "HYBRID",
    "createdAt": "2026-12-03T14:19:27.583041Z"
  }
]
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `searchProcessPublicId` (consulta [0.7](#07-niveles-de-acceso)). |

#### Ejemplo con curl

```bash
curl -X GET $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/configurations \
  -H "Authorization: Bearer {access_token}"
```

### 5.3 Obtener una configuración

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/configurations/{configurationPublicId}` |
| Método | `GET` |
| Descripción | Devuelve una configuración de un proceso de búsqueda del usuario autenticado. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |
| `configurationPublicId` | string (UUID) | Identificador de la configuración, tomado de un `ConfigurationResponse`. |

#### Respuesta `200 OK`

Devuelve un `ConfigurationResponse` (consulta [A.2](#configurationresponse)).

```json
{
  "publicId": "c4e2a7b9-1f3d-4b6a-8e5c-2d9f7a1b3c58",
  "name": "Java backend in Madrid",
  "description": "Mid-level backend roles with Java",
  "jobPosition": "Backend developer",
  "excludedKeywords": "PHP, .NET",
  "technologies": "Java, Spring Boot, PostgreSQL",
  "experience": "3 years",
  "location": "Madrid, Spain",
  "workMode": "HYBRID",
  "createdAt": "2026-12-03T14:19:27.583041Z"
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `searchProcessPublicId` (consulta [0.7](#07-niveles-de-acceso)). |
| 404 | `CONFIGURATION_NOT_FOUND` | Ninguna configuración de este proceso de búsqueda tiene este `configurationPublicId` (consulta [0.7](#07-niveles-de-acceso)). |

#### Ejemplo con curl

```bash
curl -X GET $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/configurations/c4e2a7b9-1f3d-4b6a-8e5c-2d9f7a1b3c58 \
  -H "Authorization: Bearer {access_token}"
```

## 6. Ofertas

### 6.1 Listar las ofertas

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/offers` |
| Método | `GET` |
| Descripción | Devuelve una página de las ofertas de un proceso de búsqueda del usuario autenticado. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |

#### Parámetros de consulta

| Nombre | Tipo | Obligatorio | Valor por defecto | Descripción |
|---|---|---|---|---|
| `favourite` | boolean | No | Ninguno | `true` devuelve solo las ofertas favoritas, `false` solo las demás. Sin él, se devuelven todas las ofertas. |

El endpoint también acepta `page`, `size` y `sort` (consulta [0.5](#05-paginación)).

#### Respuesta `200 OK`

Devuelve una página (consulta [0.5](#05-paginación)) cuyos elementos de `content` son `OfferSummaryResponse` (consulta [A.2](#offersummaryresponse)).

```json
{
  "content": [
    {
      "publicId": "e7d3b1a5-6c2f-4e8d-9b4a-1f5c7e9d2a36",
      "title": "Desarrollador Backend Java",
      "technologies": "Java, Spring Boot, PostgreSQL, Docker",
      "experience": "Semi Senior (3+ años)",
      "location": "Madrid, España",
      "workMode": "HYBRID",
      "jobPlatform": "Get on Board",
      "advertiser": "Acme Tech",
      "publicationDate": "2026-12-02T09:30:00Z",
      "receivedAt": "2026-12-03T14:21:05.482317Z",
      "score": 85.00,
      "justification": "Encaja con Java, Spring Boot y PostgreSQL, en Madrid y con modalidad híbrida.",
      "unread": true,
      "configurationPublicId": "c4e2a7b9-1f3d-4b6a-8e5c-2d9f7a1b3c58",
      "configurationName": "Java backend in Madrid",
      "favourite": false
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `searchProcessPublicId` (consulta [0.7](#07-niveles-de-acceso)). |

#### Ejemplo con curl

```bash
curl -X GET "$BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/offers?sort=score,desc&page=0&size=20" \
  -H "Authorization: Bearer {access_token}"
```

### 6.2 Obtener una oferta

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/offers/{offerPublicId}` |
| Método | `GET` |
| Descripción | Devuelve una oferta de un proceso de búsqueda del usuario autenticado, con todas sus evaluaciones. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |
| `offerPublicId` | string (UUID) | Identificador de la oferta, tomado de un `OfferSummaryResponse`. |

#### Respuesta `200 OK`

Devuelve un `OfferDetailResponse` (consulta [A.2](#offerdetailresponse)).

```json
{
  "publicId": "e7d3b1a5-6c2f-4e8d-9b4a-1f5c7e9d2a36",
  "title": "Desarrollador Backend Java",
  "description": "Buscamos un desarrollador backend con Java y Spring Boot para nuestro equipo de pagos.",
  "url": "https://www.getonbrd.com/jobs/programming/desarrollador-backend-java-acme-tech-madrid",
  "technologies": "Java, Spring Boot, PostgreSQL, Docker",
  "experience": "Semi Senior (3+ años)",
  "location": "Madrid, España",
  "workMode": "HYBRID",
  "jobPlatform": "Get on Board",
  "advertiser": "Acme Tech",
  "publicationDate": "2026-12-02T09:30:00Z",
  "receivedAt": "2026-12-03T14:21:05.482317Z",
  "score": 85.00,
  "justification": "Encaja con Java, Spring Boot y PostgreSQL, en Madrid y con modalidad híbrida.",
  "configurationPublicId": "c4e2a7b9-1f3d-4b6a-8e5c-2d9f7a1b3c58",
  "configurationName": "Java backend in Madrid",
  "favourite": false,
  "evaluations": [
    {
      "configurationPublicId": "c4e2a7b9-1f3d-4b6a-8e5c-2d9f7a1b3c58",
      "configurationName": "Java backend in Madrid",
      "score": 85.00,
      "justification": "Encaja con Java, Spring Boot y PostgreSQL, en Madrid y con modalidad híbrida.",
      "evaluatedAt": "2026-12-03T14:21:05.482317Z"
    }
  ]
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `searchProcessPublicId` (consulta [0.7](#07-niveles-de-acceso)). |
| 404 | `OFFER_NOT_FOUND` | El proceso de búsqueda no evaluó ninguna oferta con este `offerPublicId`. |

#### Ejemplo con curl

```bash
curl -X GET $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/offers/e7d3b1a5-6c2f-4e8d-9b4a-1f5c7e9d2a36 \
  -H "Authorization: Bearer {access_token}"
```

#### Notas

- Una solicitud exitosa marca la oferta como leída (consulta [B.2](#b2-oferta-en-un-proceso-de-búsqueda)).

### 6.3 Evaluar una oferta

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/evaluations` |
| Método | `POST` |
| Descripción | Puntúa una oferta de un proceso de búsqueda del usuario autenticado con la configuración actual del proceso, y guarda el resultado como una evaluación nueva. |
| Acceso | Autenticado |
| Precondiciones | El proceso de búsqueda tiene una configuración actual. |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |
| `offerPublicId` | string (UUID) | Identificador de la oferta, tomado de un `OfferSummaryResponse`. |

#### Respuesta `201 Created`

Devuelve un `OfferEvaluationResponse` (consulta [A.2](#offerevaluationresponse)).

```json
{
  "configurationPublicId": "5b8f2d4c-9a1e-4c7b-8d3f-6e2a9c1b4f70",
  "configurationName": "Remote Java backend",
  "score": 72,
  "justification": "Pide Java y Spring Boot, pero la modalidad es híbrida en Madrid y no remota.",
  "evaluatedAt": "2026-12-03T14:32:18.906154Z"
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `searchProcessPublicId` (consulta [0.7](#07-niveles-de-acceso)). |
| 404 | `OFFER_NOT_FOUND` | El proceso de búsqueda no evaluó ninguna oferta con este `offerPublicId`. |
| 409 | `SEARCH_PROCESS_WITHOUT_CONFIGURATION` | El proceso de búsqueda no tiene configuración actual. |
| 409 | `EVALUATION_ALREADY_EXISTS` | El proceso de búsqueda ya evaluó esta oferta con su configuración actual. |
| 429 | `EVALUATION_LIMIT_EXCEEDED` | El usuario alcanzó el límite de evaluaciones manuales (consulta [0.8](#08-límites)). |
| 503 | `EVALUATION_UNAVAILABLE` | La llamada a la IA falló (consulta el [Apéndice C](#apéndice-c-integración-con-ia)). |

#### Ejemplo con curl

```bash
curl -X POST $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/offers/e7d3b1a5-6c2f-4e8d-9b4a-1f5c7e9d2a36/evaluations \
  -H "Authorization: Bearer {access_token}"
```

#### Notas

- Para saber cuándo se puede volver a evaluar una oferta, consulta la regla de evaluación en [A.3](#a3-relaciones-entre-recursos) y cómo cambiar la configuración actual en [4.8](#48-asignar-la-configuración-actual).

### 6.4 Agregar una oferta a favoritos

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite` |
| Método | `PUT` |
| Descripción | Marca una oferta de un proceso de búsqueda del usuario autenticado como favorita en ese proceso. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |
| `offerPublicId` | string (UUID) | Identificador de la oferta, tomado de un `OfferSummaryResponse`. |

#### Respuesta `204 No Content`

Sin cuerpo de respuesta.

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `searchProcessPublicId` (consulta [0.7](#07-niveles-de-acceso)). |
| 404 | `OFFER_NOT_FOUND` | El proceso de búsqueda no evaluó ninguna oferta con este `offerPublicId`. |

#### Ejemplo con curl

```bash
curl -X PUT $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/offers/e7d3b1a5-6c2f-4e8d-9b4a-1f5c7e9d2a36/favourite \
  -H "Authorization: Bearer {access_token}"
```

### 6.5 Quitar una oferta de favoritos

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite` |
| Método | `DELETE` |
| Descripción | Quita la marca de favorita de una oferta de un proceso de búsqueda del usuario autenticado. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |
| `offerPublicId` | string (UUID) | Identificador de la oferta, tomado de un `OfferSummaryResponse`. |

#### Respuesta `204 No Content`

Sin cuerpo de respuesta.

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `searchProcessPublicId` (consulta [0.7](#07-niveles-de-acceso)). |
| 404 | `OFFER_NOT_FOUND` | El proceso de búsqueda no evaluó ninguna oferta con este `offerPublicId`. |

#### Ejemplo con curl

```bash
curl -X DELETE $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/offers/e7d3b1a5-6c2f-4e8d-9b4a-1f5c7e9d2a36/favourite \
  -H "Authorization: Bearer {access_token}"
```

## 7. Análisis

### 7.1 Listar los análisis

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses` |
| Método | `GET` |
| Descripción | Devuelve todos los análisis de una oferta de un proceso de búsqueda del usuario autenticado, del más reciente al más antiguo. |
| Acceso | Autenticado |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |
| `offerPublicId` | string (UUID) | Identificador de la oferta, tomado de un `OfferSummaryResponse`. |

#### Respuesta `200 OK`

Devuelve un array de `AnalysisResponse` (consulta [A.2](#analysisresponse)). El array está vacío cuando la oferta no tiene análisis en el proceso de búsqueda.

```json
[
  {
    "configurationPublicId": "5b8f2d4c-9a1e-4c7b-8d3f-6e2a9c1b4f70",
    "configurationName": "Remote Java backend",
    "cvPublicId": "3f6c9a1e-7b2d-4c8e-9a5f-1d2e3b4c5a69",
    "cvFileName": "john-doe-cv.pdf",
    "result": {
      "relevance": "La oferta encaja con tu experiencia en Java y Spring Boot, pero es híbrida en Madrid y no remota como buscas.",
      "applicationTips": "Destaca tus proyectos con Spring Boot y PostgreSQL y pregunta si admiten más días de teletrabajo.",
      "cvStrengths": "Experiencia con Java, Spring Boot y PostgreSQL.",
      "cvGaps": "El CV no muestra experiencia con Docker.",
      "cvSuggestions": "Añade los proyectos en los que usaste Docker, si los tienes."
    },
    "analyzedAt": "2026-12-03T14:35:47.218903Z"
  }
]
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `searchProcessPublicId` (consulta [0.7](#07-niveles-de-acceso)). |
| 404 | `OFFER_NOT_FOUND` | El proceso de búsqueda no evaluó ninguna oferta con este `offerPublicId`. |

#### Ejemplo con curl

```bash
curl -X GET $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/offers/e7d3b1a5-6c2f-4e8d-9b4a-1f5c7e9d2a36/analyses \
  -H "Authorization: Bearer {access_token}"
```

### 7.2 Analizar una oferta

| Atributo | Detalle |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses` |
| Método | `POST` |
| Descripción | Analiza una oferta de un proceso de búsqueda del usuario autenticado con la configuración actual y el CV del proceso, y guarda el resultado como un análisis nuevo. |
| Acceso | Autenticado |
| Precondiciones | El proceso de búsqueda tiene una configuración actual y un CV. |
| Headers | `Authorization: Bearer {access_token}` |

#### Parámetros de ruta

| Nombre | Tipo | Descripción |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identificador del proceso de búsqueda, tomado de un `SearchProcessResponse`. |
| `offerPublicId` | string (UUID) | Identificador de la oferta, tomado de un `OfferSummaryResponse`. |

#### Respuesta `201 Created`

Devuelve un `AnalysisResponse` (consulta [A.2](#analysisresponse)).

```json
{
  "configurationPublicId": "5b8f2d4c-9a1e-4c7b-8d3f-6e2a9c1b4f70",
  "configurationName": "Remote Java backend",
  "cvPublicId": "3f6c9a1e-7b2d-4c8e-9a5f-1d2e3b4c5a69",
  "cvFileName": "john-doe-cv.pdf",
  "result": {
    "relevance": "La oferta encaja con tu experiencia en Java y Spring Boot, pero es híbrida en Madrid y no remota como buscas.",
    "applicationTips": "Destaca tus proyectos con Spring Boot y PostgreSQL y pregunta si admiten más días de teletrabajo.",
    "cvStrengths": "Experiencia con Java, Spring Boot y PostgreSQL.",
    "cvGaps": "El CV no muestra experiencia con Docker.",
    "cvSuggestions": "Añade los proyectos en los que usaste Docker, si los tienes."
  },
  "analyzedAt": "2026-12-03T14:35:47.218903Z"
}
```

#### Errores

| Estado | Código | Cuándo ocurre |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | Ningún proceso de búsqueda del usuario autenticado tiene este `searchProcessPublicId` (consulta [0.7](#07-niveles-de-acceso)). |
| 404 | `OFFER_NOT_FOUND` | El proceso de búsqueda no evaluó ninguna oferta con este `offerPublicId`. |
| 409 | `SEARCH_PROCESS_WITHOUT_CONFIGURATION` | El proceso de búsqueda no tiene configuración actual. |
| 409 | `SEARCH_PROCESS_WITHOUT_CV` | El proceso de búsqueda no tiene CV. |
| 409 | `ANALYSIS_ALREADY_EXISTS` | La oferta ya tiene un análisis con la configuración actual y el CV del proceso de búsqueda. |
| 429 | `ANALYSIS_LIMIT_EXCEEDED` | El usuario alcanzó el límite de análisis (consulta [0.8](#08-límites)). |
| 503 | `ANALYSIS_UNAVAILABLE` | La llamada a la IA falló (consulta el [Apéndice C](#apéndice-c-integración-con-ia)). |

#### Ejemplo con curl

```bash
curl -X POST $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/offers/e7d3b1a5-6c2f-4e8d-9b4a-1f5c7e9d2a36/analyses \
  -H "Authorization: Bearer {access_token}"
```

---

## Apéndice A. Modelos de datos y enums

### A.1 Enums

#### SearchProcessStatus

Campo `status` de un [proceso de búsqueda](#searchprocessresponse).

| Valor | Significado |
|---|---|
| `ACTIVE` | La ingesta recopila ofertas para el proceso, si tiene una configuración actual. |
| `PAUSED` | La ingesta omite el proceso. Sus ofertas siguen disponibles. Las evaluaciones manuales y los análisis siguen funcionando. |

#### Modalidad de trabajo de la configuración

Campo `workMode` de una [configuración](#configurationresponse). `null` significa sin preferencia.

| Valor | Significado |
|---|---|
| `REMOTE` | El usuario quiere trabajo remoto. |
| `HYBRID` | El usuario quiere trabajo híbrido. |
| `ONSITE` | El usuario quiere trabajo presencial. |

#### Modalidad de trabajo de la oferta

Campo `workMode` de una oferta.

| Valor | Significado |
|---|---|
| `REMOTE` | La oferta es totalmente remota, o remota solo desde algunos países. |
| `HYBRID` | La oferta es en parte remota y en parte presencial. |
| `ONSITE` | La oferta no tiene trabajo remoto. |
| `UNKNOWN` | Get on Board no indica la modalidad de trabajo. |

### A.2 Objetos

Esta sección enumera objetos JSON de la API, tal como los ve el cliente; no son entidades de la base de datos. Primero van los objetos de respuesta, y el único cuerpo de solicitud que comparten dos endpoints está en [Objetos de solicitud compartidos](#objetos-de-solicitud-compartidos). En estos objetos de respuesta, "Obligatorio: No" significa que el campo puede ser `null`.

#### UserResponse

Lo devuelve: `GET /users/me`.

| Campo | Tipo | Obligatorio | Descripción |
|---|---|---|---|
| `publicId` | string (UUID) | Sí | Identificador de la cuenta, generado por el servidor en el registro. |
| `email` | string | Sí | Email de la cuenta, tal como se guardó en el registro (consulta [1.1](#11-registrarse)). |
| `createdAt` | string (timestamp) | Sí | Momento en que se creó la cuenta, en el registro. |
| `updatedAt` | string (timestamp) | Sí | Momento del último cambio en la cuenta. Se asigna en el registro y se actualiza en cada cambio de contraseña. |

#### AuthResponse

Lo devuelven: `POST /auth/login` y `POST /auth/refresh`.

| Campo | Tipo | Obligatorio | Descripción |
|---|---|---|---|
| `accessToken` | string | Sí | Access token nuevo, emitido con esta respuesta (consulta [0.3](#03-autenticación)). |
| `refreshToken` | string | Sí | Refresh token nuevo, emitido con esta respuesta (consulta [0.3](#03-autenticación)). |
| `expiresInSeconds` | integer | Sí | Tiempo de vida de `accessToken`, en segundos, contado desde que se emitió. |

#### SearchProcessResponse

Lo devuelven:

- directamente: `POST /search-processes`, `GET /search-processes/{publicId}`, `PUT /search-processes/{publicId}`, `POST /search-processes/{publicId}/pause`, `POST /search-processes/{publicId}/resume`, `PUT /search-processes/{publicId}/cv/{cvPublicId}` y `PUT /search-processes/{publicId}/configuration/{configurationPublicId}`;
- como los elementos del array que devuelve `GET /search-processes`.

| Campo | Tipo | Obligatorio | Descripción |
|---|---|---|---|
| `publicId` | string (UUID) | Sí | Identificador del proceso de búsqueda, generado por el servidor cuando se crea el proceso. |
| `name` | string | Sí | Nombre que dio el usuario. El servidor quita los espacios en blanco iniciales y finales antes de guardarlo. |
| `description` | string | No | Descripción que dio el usuario. El servidor quita los espacios en blanco iniciales y finales antes de guardarla. Guarda `null` cuando el usuario no envió ninguna, envió una cadena vacía o solo espacios en blanco. |
| `status` | [SearchProcessStatus](#searchprocessstatus) | Sí | Estado actual del proceso. Las transiciones están en [B.1](#b1-proceso-de-búsqueda). |
| `currentConfigurationPublicId` | string (UUID) | No | Configuración que el proceso usa ahora. `null` hasta que se asigna una. |
| `cvPublicId` | string (UUID) | No | CV asignado al proceso. `null` hasta que se asigna uno. |
| `createdAt` | string (timestamp) | Sí | Momento en que se creó el proceso. Nunca cambia. |
| `updatedAt` | string (timestamp) | Sí | Momento del último cambio, incluidos los cambios de estado, de CV y de configuración. |

#### ConfigurationResponse

Lo devuelven:

- directamente: `POST /search-processes/{searchProcessPublicId}/configurations` y `GET /search-processes/{searchProcessPublicId}/configurations/{configurationPublicId}`;
- como los elementos del array que devuelve `GET /search-processes/{searchProcessPublicId}/configurations`.

| Campo | Tipo | Obligatorio | Descripción |
|---|---|---|---|
| `publicId` | string (UUID) | Sí | Identificador de la configuración, generado por el servidor cuando se crea la configuración. |
| `name` | string | Sí | Nombre que dio el usuario. El servidor quita los espacios en blanco iniciales y finales antes de guardarlo. |
| `description` | string | No | Descripción que dio el usuario. El servidor quita los espacios en blanco iniciales y finales antes de guardarla. Guarda `null` cuando el usuario no envió ninguna, envió una cadena vacía o solo espacios en blanco. |
| `jobPosition` | string | Sí | Puesto buscado. El servidor quita los espacios en blanco iniciales y finales antes de guardarlo. La ingesta lo usa como texto de búsqueda en Get on Board. |
| `excludedKeywords` | string | No | Palabras clave que el usuario no quiere en una oferta, como una lista separada por `, `. Antes de guardarlo, el servidor divide el valor en cada coma, quita los espacios en blanco iniciales y finales de cada elemento, descarta los elementos vacíos y descarta los elementos repetidos, sin distinguir mayúsculas de minúsculas y conservando el primero. Guarda `null` cuando no queda ningún elemento. |
| `technologies` | string | No | Tecnologías que el usuario quiere, como una lista separada por `, `. El servidor lo normaliza de la misma forma que `excludedKeywords` antes de guardarlo. |
| `experience` | string | No | Nivel de experiencia que el usuario quiere, como texto libre. El servidor quita los espacios en blanco iniciales y finales antes de guardarlo. Guarda `null` cuando el usuario no envió ninguno, envió una cadena vacía o solo espacios en blanco. |
| `location` | string | No | Ubicación que el usuario quiere, como texto libre. El servidor quita los espacios en blanco iniciales y finales antes de guardarla. Guarda `null` cuando el usuario no envió ninguna, envió una cadena vacía o solo espacios en blanco. |
| `workMode` | [Modalidad de trabajo de la configuración](#modalidad-de-trabajo-de-la-configuración) | No | Modalidad de trabajo que el usuario quiere, tal como la envió el usuario. |
| `createdAt` | string (timestamp) | Sí | Momento en que se creó la configuración. |

#### CvResponse

Lo devuelven:

- directamente: `POST /cvs`;
- como los elementos del array que devuelve `GET /cvs`.

| Campo | Tipo | Obligatorio | Descripción |
|---|---|---|---|
| `publicId` | string (UUID) | Sí | Identificador del CV, generado por el servidor cuando se sube el CV. |
| `fileName` | string | Sí | Nombre del archivo subido, tal como lo envió el cliente. El servidor no lo cambia. |
| `createdAt` | string (timestamp) | Sí | Momento en que se subió el CV. |

#### OfferSummaryResponse

Una oferta en un proceso de búsqueda, con su evaluación actual.

Lo devuelve: como los elementos del array `content` de la página que devuelve `GET /search-processes/{searchProcessPublicId}/offers`.

| Campo | Tipo | Obligatorio | Descripción |
|---|---|---|---|
| `publicId` | string (UUID) | Sí | Identificador de la oferta, generado por el servidor cuando guarda la oferta. |
| `title` | string | Sí | Título de la oferta, tomado de Get on Board. |
| `technologies` | string | Sí | Tecnologías de la oferta, tomadas de sus etiquetas de Get on Board, como una lista separada por `, `. Una cadena vacía cuando la oferta no tiene etiquetas. |
| `experience` | string | No | Nivel de experiencia que pide la oferta, completado por la IA (consulta el [Apéndice C](#apéndice-c-integración-con-ia)). `null` cuando la oferta no lo indica. |
| `location` | string | No | Ubicación de la oferta, completada por la IA (consulta el [Apéndice C](#apéndice-c-integración-con-ia)). `null` cuando la oferta no la indica. |
| `workMode` | [Modalidad de trabajo de la oferta](#modalidad-de-trabajo-de-la-oferta) | Sí | Modalidad de trabajo de la oferta. |
| `jobPlatform` | string | Sí | Plataforma de la que viene la oferta. Siempre `Get on Board`. |
| `advertiser` | string | Sí | Empresa que publicó la oferta. `Unknown` cuando Get on Board no indica ninguna. |
| `publicationDate` | string (timestamp) | Sí | Momento en que la oferta se publicó en Get on Board. |
| `receivedAt` | string (timestamp) | Sí | Momento en que se guardó la evaluación actual. |
| `score` | number | Sí | `score` de la evaluación actual (consulta [OfferEvaluationResponse](#offerevaluationresponse)). |
| `justification` | string | Sí | `justification` de la evaluación actual (consulta [OfferEvaluationResponse](#offerevaluationresponse)). |
| `unread` | boolean | Sí | Estado de lectura de la evaluación actual (consulta [B.2](#b2-oferta-en-un-proceso-de-búsqueda)). |
| `configurationPublicId` | string (UUID) | Sí | Configuración usada para la evaluación actual. |
| `configurationName` | string | Sí | Nombre de esa configuración. |
| `favourite` | boolean | Sí | Si la oferta es favorita en este proceso de búsqueda. |

#### OfferDetailResponse

Una oferta en un proceso de búsqueda, con su evaluación actual y todas sus evaluaciones.

Lo devuelve: `GET /search-processes/{searchProcessPublicId}/offers/{offerPublicId}`.

| Campo | Tipo | Obligatorio | Descripción |
|---|---|---|---|
| `publicId` | string (UUID) | Sí | Igual que en [OfferSummaryResponse](#offersummaryresponse). |
| `title` | string | Sí | Igual que en [OfferSummaryResponse](#offersummaryresponse). |
| `description` | string | Sí | Texto de la oferta, tomado de Get on Board. |
| `url` | string | Sí | URL pública de la oferta en Get on Board. |
| `technologies` | string | Sí | Igual que en [OfferSummaryResponse](#offersummaryresponse). |
| `experience` | string | No | Igual que en [OfferSummaryResponse](#offersummaryresponse). |
| `location` | string | No | Igual que en [OfferSummaryResponse](#offersummaryresponse). |
| `workMode` | [Modalidad de trabajo de la oferta](#modalidad-de-trabajo-de-la-oferta) | Sí | Igual que en [OfferSummaryResponse](#offersummaryresponse). |
| `jobPlatform` | string | Sí | Igual que en [OfferSummaryResponse](#offersummaryresponse). |
| `advertiser` | string | Sí | Igual que en [OfferSummaryResponse](#offersummaryresponse). |
| `publicationDate` | string (timestamp) | Sí | Igual que en [OfferSummaryResponse](#offersummaryresponse). |
| `receivedAt` | string (timestamp) | Sí | Igual que en [OfferSummaryResponse](#offersummaryresponse). |
| `score` | number | Sí | Igual que en [OfferSummaryResponse](#offersummaryresponse). |
| `justification` | string | Sí | Igual que en [OfferSummaryResponse](#offersummaryresponse). |
| `configurationPublicId` | string (UUID) | Sí | Igual que en [OfferSummaryResponse](#offersummaryresponse). |
| `configurationName` | string | Sí | Igual que en [OfferSummaryResponse](#offersummaryresponse). |
| `favourite` | boolean | Sí | Igual que en [OfferSummaryResponse](#offersummaryresponse). |
| `evaluations` | array de [OfferEvaluationResponse](#offerevaluationresponse) | Sí | Todas las evaluaciones de la oferta en este proceso de búsqueda, de la más reciente a la más antigua. La primera es la evaluación actual. |

#### OfferEvaluationResponse

Una puntuación de una oferta en un proceso de búsqueda, hecha con una configuración.

Lo devuelven:

- directamente: `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/evaluations`;
- anidado: como los elementos del array `evaluations` en la respuesta de `GET /search-processes/{searchProcessPublicId}/offers/{offerPublicId}`.

| Campo | Tipo | Obligatorio | Descripción |
|---|---|---|---|
| `configurationPublicId` | string (UUID) | Sí | Configuración usada para la puntuación. |
| `configurationName` | string | Sí | Nombre de esa configuración. |
| `score` | number | Sí | De 0 a 100, asignada por la IA. Más alta significa mejor coincidencia. |
| `justification` | string | Sí | Explicación breve de la puntuación, escrita por la IA, de como máximo 500 caracteres. |
| `evaluatedAt` | string (timestamp) | Sí | Momento en que se guardó la evaluación, por la ingesta o por una evaluación manual. |

#### AnalysisResponse

Un análisis con IA de una oferta en un proceso de búsqueda, hecho con una configuración y un CV.

Lo devuelven:

- directamente: `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses`;
- como los elementos del array que devuelve `GET /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses`.

| Campo | Tipo | Obligatorio | Descripción |
|---|---|---|---|
| `configurationPublicId` | string (UUID) | Sí | Configuración usada para el análisis. |
| `configurationName` | string | Sí | Nombre de esa configuración. |
| `cvPublicId` | string (UUID) | Sí | CV usado para el análisis. |
| `cvFileName` | string | Sí | Nombre de archivo de ese CV. |
| `result` | [AnalysisResultResponse](#analysisresultresponse) | Sí | Texto del análisis, escrito por la IA. |
| `analyzedAt` | string (timestamp) | Sí | Momento en que se guardó el análisis. |

#### AnalysisResultResponse

Lo devuelven: anidado, como el campo `result` de [AnalysisResponse](#analysisresponse), en los dos endpoints que lo devuelven.

Todos los campos son texto escrito por la IA y nunca están en blanco.

| Campo | Tipo | Obligatorio | Descripción |
|---|---|---|---|
| `relevance` | string | Sí | Por qué la oferta importa, o no, para lo que busca el usuario, incluido si su nivel encaja con el usuario. |
| `applicationTips` | string | Sí | Qué destacar del CV y cómo encarar la postulación. |
| `cvStrengths` | string | Sí | Qué del CV coincide con lo que pide la oferta. |
| `cvGaps` | string | Sí | Qué pide la oferta que el CV no muestra. |
| `cvSuggestions` | string | Sí | Cambios concretos para adaptar el CV a la oferta. |

#### Objetos de solicitud compartidos

##### RefreshTokenRequest

Cuerpo JSON de la solicitud de `POST /auth/refresh` y `POST /auth/logout`.

| Campo | Tipo | Obligatorio | Validación | Descripción |
|---|---|---|---|---|
| `refreshToken` | string | Sí | No en blanco | Un refresh token tomado de un [AuthResponse](#authresponse). |

### A.3 Relaciones entre recursos

| Recurso | Contiene | Reglas |
|---|---|---|
| Usuario | CVs, procesos de búsqueda, sesiones | Eliminar la cuenta elimina sus sesiones, todos sus procesos de búsqueda con su contenido y todos sus CVs con sus archivos. |
| CV | Un archivo PDF | Pertenece a un usuario. Cualquier cantidad de procesos de búsqueda de ese usuario puede usarlo. Ningún endpoint elimina un solo CV: los CVs se eliminan solo junto con la cuenta. |
| Proceso de búsqueda | Configuraciones, evaluaciones de ofertas, favoritos, análisis | Tiene como máximo una configuración actual y como máximo un CV. Una vez asignados, ninguno de los dos se puede quitar, solo reemplazar. Eliminar el proceso elimina sus configuraciones, evaluaciones, favoritos y análisis. Conserva el CV y las ofertas en sí. |
| Configuración | Criterios de búsqueda | Pertenece a un proceso de búsqueda. Ningún endpoint la cambia ni la elimina. Crear una configuración no la convierte en la actual. Las configuraciones anteriores quedan como historial. |
| Oferta | Datos de la oferta de trabajo recopilados de Get on Board | Compartida por todos los usuarios: la misma oferta tiene el mismo `publicId` en todos los procesos de búsqueda. Un proceso de búsqueda ve una oferta solo después de haberla evaluado. Un proceso tiene como máximo una evaluación de una oferta por configuración. Solo una oferta evaluada puede ser favorita o analizarse. |
| Análisis | Secciones de texto escritas por la IA | Como máximo uno por proceso de búsqueda, oferta, configuración y CV. Los análisis anteriores quedan como historial. |

## Apéndice B. Ciclos de vida

### B.1 Proceso de búsqueda

Estados: [`ACTIVE` y `PAUSED`](#searchprocessstatus).

| Desde | Hacia | Disparador | Condición |
|---|---|---|---|
| No existe | `ACTIVE` | `POST /search-processes` | El usuario está por debajo del límite de procesos de búsqueda (consulta [0.8](#08-límites)). |
| `ACTIVE` | `PAUSED` | `POST /search-processes/{publicId}/pause` | Siempre. |
| `PAUSED` | `ACTIVE` | `POST /search-processes/{publicId}/resume` | Siempre. |
| `PAUSED` | `PAUSED` | `POST /search-processes/{publicId}/pause` | Siempre. Nada cambia y la solicitud tiene éxito. |
| `ACTIVE` | `ACTIVE` | `POST /search-processes/{publicId}/resume` | Siempre. Nada cambia y la solicitud tiene éxito. |
| `ACTIVE` o `PAUSED` | Eliminado | `DELETE /search-processes/{publicId}` | Siempre. |

Ningún scheduler ni tarea en segundo plano cambia el estado de un proceso de búsqueda, y todas las transiciones anteriores están permitidas.

### B.2 Oferta en un proceso de búsqueda

Una oferta en un proceso de búsqueda tiene dos indicadores independientes:

- **Estado de lectura** (`unread` en el listado de ofertas): pertenece a la evaluación actual, que es la más reciente. Una evaluación nueva empieza como no leída.
- **Favorita** (`favourite`): pertenece a la oferta en ese proceso.

| Desde | Hacia | Disparador | Condición |
|---|---|---|---|
| No está en el proceso | No leída | Ingesta | Consulta "Ingesta" más abajo. |
| No leída | Leída | `GET /search-processes/{searchProcessPublicId}/offers/{offerPublicId}` | La solicitud tiene éxito (200), sea cual sea el estado del proceso. Una solicitud fallida no cambia nada. |
| Leída o no leída | No leída | `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/evaluations` | El proceso tiene una configuración actual y ninguna evaluación de la oferta con ella, y la llamada a la IA tiene éxito. La evaluación nueva se convierte en la actual. |
| No favorita | Favorita | `PUT /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite` | Siempre. En una oferta favorita, nada cambia y la solicitud tiene éxito. |
| Favorita | No favorita | `DELETE /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite` | Siempre. |
| En el proceso | Eliminada | `DELETE /search-processes/{publicId}` o limpieza de ofertas | Consulta "Limpieza de ofertas" más abajo. |

Ningún endpoint marca una oferta como no leída directamente. Listar las ofertas no cambia su estado de lectura.

#### Ingesta

La ingesta recopila ofertas de Get on Board para un proceso de búsqueda y las puntúa con IA. Se ejecuta en segundo plano, así que ninguna solicitud de un cliente la espera, y nunca devuelve un error a un cliente.

- **Ejecución inmediata:** empieza cuando un proceso de búsqueda recibe su primera configuración actual, después de que termina la solicitud que la asigna. Se cuenta contra un límite por usuario (consulta [0.8](#08-límites)). Asignar otra configuración más adelante no inicia una.
- **Ejecución periódica:** procesa cada proceso de búsqueda `ACTIVE`, uno tras otro. El primer ciclo empieza 1 minuto después de que arranca el servidor. Cada ciclo siguiente empieza 6 horas después de que termina el anterior.

Estos horarios describen la configuración por defecto, en la que la ingesta está activada.

Una ejecución no hace nada para un proceso `PAUSED` (consulta [A.1](#searchprocessstatus)), ni cuando el proceso no tiene configuración actual o ya tiene una ejecución en curso. Si no, hace lo siguiente:

1. Busca en Get on Board con el `jobPosition` de la configuración. La búsqueda también usa el país de `location`, cuando JobLens reconoce uno, y si `workMode` es `REMOTE`.
2. Descarta las ofertas cuya modalidad de trabajo difiere del `workMode` de la configuración, cuando está definido. Las ofertas con modalidad de trabajo `UNKNOWN` también se descartan.
3. Omite las ofertas sin fecha de publicación y las ofertas que el proceso ya evaluó con cualquier configuración. Por eso, asignar una configuración nueva no vuelve a puntuar las ofertas existentes: usa la evaluación manual.
4. Puntúa las demás ofertas con la configuración actual, hasta el límite por ejecución (consulta [0.8](#08-límites)). Espera 15 segundos entre ofertas.

Si la normalización o la puntuación de una oferta falla, esa oferta queda fuera del proceso, y una ejecución posterior la vuelve a intentar.

#### Limpieza de ofertas

Todos los días a las 04:00 (hora del servidor), el servidor elimina las ofertas obsoletas. Este horario describe la configuración por defecto, en la que la limpieza está activada. Una oferta es obsoleta cuando JobLens la guardó hace más tiempo que el período de retención (consulta [0.8](#08-límites)) y ningún proceso de búsqueda la evaluó durante ese período. La fecha de publicación no influye. Eliminar una oferta también elimina sus evaluaciones, favoritos y análisis en todos los procesos de búsqueda.

## Apéndice C. Integración con IA

JobLens usa IA a través de **Groq**, un proveedor externo de LLM (modelo de lenguaje de gran tamaño). Solo el servidor llama a Groq; los clientes nunca lo hacen.

| Función | Cuándo se ejecuta | Datos enviados a Groq |
|---|---|---|
| Normalización de ofertas | Durante la ingesta, una vez por cada oferta nueva, antes de que JobLens la guarde | Solo datos de la oferta tomados de Get on Board: título, modalidad de trabajo, tecnologías, descripción, seniority, países y regiones. Ningún dato del usuario. Con la respuesta se completan `experience` y `location` de la oferta. |
| Puntuación de ofertas | Durante la ingesta y en la evaluación manual | El título, las tecnologías, la experiencia, la ubicación, la modalidad de trabajo y la descripción de la oferta. Los campos `jobPosition`, `description`, `technologies`, `excludedKeywords`, `experience`, `location` y `workMode` de la configuración. |
| Análisis de ofertas | En `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses` | Los mismos datos de la oferta que en la puntuación, más el nombre de la empresa. Los mismos campos de la configuración que en la puntuación. **El texto extraído del CV del proceso de búsqueda.** |

Qué sale de JobLens:

- **Texto del CV:** el texto extraído del CV se envía a Groq solo para los análisis. El archivo PDF en sí nunca se envía.
- **Texto de las ofertas:** las descripciones de las ofertas se envían en las tres funciones.
- **No se envía:** el email y la contraseña del usuario, ni los nombres de los procesos de búsqueda, las configuraciones y los CVs.
- **Truncamiento:** los textos largos se recortan antes de enviarse (consulta [0.8](#08-límites)).

Qué observa el cliente:

- **Idioma:** a la IA se le indica que escriba las justificaciones y los análisis en español. El servidor no impone el idioma.
- **Llamadas síncronas:** la evaluación manual y el análisis responden solo después de que termina la llamada a la IA.
- **Timeouts:** cada llamada a Groq tiene un timeout de conexión de 30 segundos y un timeout de lectura de 30 segundos.
- **Reintentos:** cuando Groq responde que la llamada superó el límite de tasa (HTTP 429), el servidor vuelve a intentarlo, hasta 3 intentos en total. Espera el tiempo que indica Groq. Cuando Groq no indica ningún tiempo, espera 2 segundos antes del segundo intento y 4 segundos antes del tercero. Si Groq pide una espera de más de 30 segundos, el servidor deja de reintentar y la llamada falla. Los demás errores de Groq no se reintentan.
- **Fallos:** la llamada falla si Groq agota el tiempo de espera, devuelve un error o devuelve una respuesta que el servidor no puede usar: una respuesta incompleta, JSON inválido, un campo faltante o en blanco, una puntuación fuera de su rango o una justificación demasiado larga (consulta [A.2](#offerevaluationresponse)). En ese caso:
  - la evaluación manual responde [`EVALUATION_UNAVAILABLE`](#apéndice-d-tabla-global-de-errores), y el análisis responde [`ANALYSIS_UNAVAILABLE`](#apéndice-d-tabla-global-de-errores). No se guarda nada, y el cliente puede volver a intentarlo;
  - durante la ingesta, consulta el [Apéndice B](#apéndice-b-ciclos-de-vida).
- **Sin caché:** cada evaluación manual y cada análisis hacen una llamada nueva a la IA.

## Apéndice D. Tabla global de errores

| Código | Estado | Significado | Se aplica a |
|---|---|---|---|
| `ACCESS_TOKEN_INVALID` | 401 | La solicitud no tiene un access token válido (consulta [0.3](#03-autenticación)). | Endpoints protegidos |
| `INVALID_REQUEST_BODY` | 400 | Falta el cuerpo, no es JSON válido, o un valor tiene el tipo JSON incorrecto o no es un valor válido del enum. | Endpoints con un cuerpo JSON |
| `UNSUPPORTED_MEDIA_TYPE` | 415 | El `Content-Type` no es el que acepta el endpoint (consulta [0.2](#02-url-base-y-formato)). La respuesta tiene un header `Accept` con los tipos aceptados. | Endpoints con un cuerpo de solicitud |
| `MISSING_REQUEST_PART` | 400 | Falta una parte obligatoria del formulario multipart. | Endpoints con un cuerpo multipart |
| `CV_FILE_SIZE_EXCEEDED` | 413 | El archivo subido o toda la solicitud de subida es más grande de lo permitido (consulta [0.8](#08-límites)). | Endpoints con un cuerpo multipart |
| `INVALID_REQUEST_PARAMETER` | 400 | Un parámetro de ruta o de consulta tiene un formato incorrecto o está fuera de rango. | Endpoints con parámetros de ruta o de consulta |
| `INTERNAL_ERROR` | 500 | Ocurrió un error inesperado del servidor. | Cualquier endpoint |
| `VALIDATION_ERROR` | 400 | Un campo del cuerpo de la solicitud incumple una regla de validación (consulta [0.4](#04-formato-de-errores)). | Específico del endpoint |
| `INVALID_CURRENT_PASSWORD` | 400 | La contraseña actual enviada en la solicitud es incorrecta. | Específico del endpoint |
| `NEW_PASSWORD_SAME_AS_CURRENT` | 400 | La contraseña nueva es igual a la actual. | Específico del endpoint |
| `CV_FILE_EMPTY` | 400 | El archivo subido está vacío. | Específico del endpoint |
| `CV_FILE_NAME_INVALID` | 400 | El nombre de archivo falta o es inválido (consulta [0.8](#08-límites)). | Específico del endpoint |
| `CV_FILE_INVALID_FORMAT` | 400 | El archivo subido no es un PDF válido. | Específico del endpoint |
| `CV_FILE_ENCRYPTED` | 400 | El PDF está protegido con contraseña. | Específico del endpoint |
| `CV_FILE_PAGE_COUNT_EXCEEDED` | 400 | El PDF tiene más páginas de las permitidas (consulta [0.8](#08-límites)). | Específico del endpoint |
| `CV_FILE_WITHOUT_TEXT` | 400 | El PDF no tiene texto. | Específico del endpoint |
| `CV_FILE_TEXT_LENGTH_EXCEEDED` | 400 | El texto del PDF es más largo de lo permitido (consulta [0.8](#08-límites)). | Específico del endpoint |
| `INVALID_CREDENTIALS` | 401 | El email o la contraseña son incorrectos. | Específico del endpoint |
| `REFRESH_TOKEN_INVALID` | 401 | El refresh token es desconocido, expiró o fue revocado. | Específico del endpoint |
| `USER_NOT_FOUND` | 404 | La cuenta del access token se eliminó mientras se procesaba la solicitud. | Específico del endpoint |
| `CV_NOT_FOUND` | 404 | El CV no existe. | Específico del endpoint |
| `SEARCH_PROCESS_NOT_FOUND` | 404 | El proceso de búsqueda no existe. | Específico del endpoint |
| `CONFIGURATION_NOT_FOUND` | 404 | La configuración no existe o pertenece a otro proceso de búsqueda. | Específico del endpoint |
| `OFFER_NOT_FOUND` | 404 | La oferta no existe, o el proceso de búsqueda no la evaluó. | Específico del endpoint |
| `EMAIL_ALREADY_EXISTS` | 409 | Ya existe una cuenta con este email. | Específico del endpoint |
| `CV_LIMIT_EXCEEDED` | 409 | El usuario ya tiene la cantidad máxima de CVs. | Específico del endpoint |
| `SEARCH_PROCESS_LIMIT_REACHED` | 409 | El usuario ya tiene la cantidad máxima de procesos de búsqueda. | Específico del endpoint |
| `SEARCH_PROCESS_WITHOUT_CONFIGURATION` | 409 | El proceso de búsqueda no tiene configuración actual. | Específico del endpoint |
| `SEARCH_PROCESS_WITHOUT_CV` | 409 | El proceso de búsqueda no tiene CV. | Específico del endpoint |
| `EVALUATION_ALREADY_EXISTS` | 409 | El proceso de búsqueda ya evaluó esta oferta con su configuración actual. | Específico del endpoint |
| `ANALYSIS_ALREADY_EXISTS` | 409 | La oferta ya tiene un análisis con la configuración actual y el CV del proceso de búsqueda. | Específico del endpoint |
| `EVALUATION_LIMIT_EXCEEDED` | 429 | El usuario alcanzó el límite de evaluaciones manuales. | Específico del endpoint |
| `ANALYSIS_LIMIT_EXCEEDED` | 429 | El usuario alcanzó el límite de análisis. | Específico del endpoint |
| `EVALUATION_UNAVAILABLE` | 503 | La llamada a la IA falló (consulta el [Apéndice C](#apéndice-c-integración-con-ia)). | Específico del endpoint |
| `ANALYSIS_UNAVAILABLE` | 503 | La llamada a la IA falló (consulta el [Apéndice C](#apéndice-c-integración-con-ia)). | Específico del endpoint |

## Apéndice E. Flujo de extremo a extremo

Este apéndice enumera las llamadas que hace un cliente para ir de una cuenta nueva a ofertas, evaluaciones y análisis, en un orden válido (hay otros órdenes posibles), y cada paso enlaza a la sección que lo documenta.

| Paso | Acción | Endpoint | Requiere | Produce |
|---|---|---|---|---|
| 1 | Registrarse ([1.1](#11-registrarse)) | `POST /auth/register` | Nada. Obligatorio para el paso 2. | La cuenta que se usa en el paso 2. |
| 2 | Iniciar sesión ([1.2](#12-iniciar-sesión)) | `POST /auth/login` | Paso 1. Obligatorio para todos los pasos posteriores. | `accessToken` y `refreshToken`. |
| 3 | Subir un CV ([3.1](#31-subir-un-cv)) | `POST /cvs` | Paso 2. Opcional; obligatorio para los pasos 7 y 12. | `publicId` del CV. |
| 4 | Crear un proceso de búsqueda ([4.1](#41-crear-un-proceso-de-búsqueda)) | `POST /search-processes` | Paso 2. Obligatorio para los pasos 5 a 12. | `publicId` del proceso de búsqueda. |
| 5 | Crear una configuración ([5.1](#51-crear-una-configuración)) | `POST /search-processes/{searchProcessPublicId}/configurations` | Paso 4. Obligatorio para el paso 6. | `publicId` de la configuración. |
| 6 | Asignar la configuración actual ([4.8](#48-asignar-la-configuración-actual)) | `PUT /search-processes/{publicId}/configuration/{configurationPublicId}` | Pasos 4 y 5. Obligatorio para los pasos 10 y 12; sin él, los pasos 8, 9 y 11 no encuentran ofertas (una página vacía y `OFFER_NOT_FOUND`). | La primera ejecución de la ingesta, que agrega ofertas al proceso de búsqueda en segundo plano (consulta [Ingesta](#ingesta)). |
| 7 | Asignar un CV ([4.7](#47-asignar-un-cv)) | `PUT /search-processes/{publicId}/cv/{cvPublicId}` | Pasos 3 y 4. Opcional; obligatorio para el paso 12. | Nada que se use después. |
| 8 | Listar las ofertas ([6.1](#61-listar-las-ofertas)) | `GET /search-processes/{searchProcessPublicId}/offers` | Paso 4; las ofertas existen solo después del paso 6. Obligatorio para los pasos 9 a 12. | `publicId` de cada oferta. |
| 9 | Obtener una oferta ([6.2](#62-obtener-una-oferta)) | `GET /search-processes/{searchProcessPublicId}/offers/{offerPublicId}` | Paso 8. Opcional. | Nada que se use después. |
| 10 | Evaluar una oferta ([6.3](#63-evaluar-una-oferta)) | `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/evaluations` | Pasos 6 y 8, con una configuración actual que todavía no evaluó esa oferta (consulta [6.3](#63-evaluar-una-oferta)). Opcional. | Nada que se use después. |
| 11 | Agregar una oferta a favoritos ([6.4](#64-agregar-una-oferta-a-favoritos)) | `PUT /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite` | Paso 8. Opcional. | Nada que se use después. |
| 12 | Analizar una oferta ([7.2](#72-analizar-una-oferta)) | `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses` | Pasos 6, 7 y 8. Opcional. | Nada que se use después. |
| 13 | Renovar los tokens ([1.3](#13-renovar-los-tokens)) | `POST /auth/refresh` | El `refreshToken` del paso 2 o de un paso 13 anterior. Opcional (consulta [0.3](#03-autenticación)). | `accessToken` y `refreshToken` nuevos. |
| 14 | Cerrar sesión ([1.4](#14-cerrar-sesión)) | `POST /auth/logout` | El `refreshToken` del paso 2 o del paso 13. Opcional. | Nada que se use después. |

## Apéndice F. Historial de cambios

| Versión | Fecha | Cambio |
|---|---|---|
| 0.0.1-SNAPSHOT | 2026-12-03 | Documentación inicial |
