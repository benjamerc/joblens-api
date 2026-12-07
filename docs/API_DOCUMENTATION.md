English | [Español](API_DOCUMENTATION.es.md)

# JobLens API Documentation

| Attribute | Detail |
|---|---|
| Project | JobLens |
| Author | Benjamín Merchán |
| Repository | https://github.com/benjamerc/joblens-api |

## Table of contents

- [0. General information](#0-general-information)
  - [0.1 Introduction](#01-introduction)
  - [0.2 Base URL and format](#02-base-url-and-format)
  - [0.3 Authentication](#03-authentication)
  - [0.4 Error format](#04-error-format)
  - [0.5 Pagination](#05-pagination)
  - [0.6 Conventions](#06-conventions)
  - [0.7 Access levels](#07-access-levels)
  - [0.8 Limits](#08-limits)
  - [0.9 Quick start](#09-quick-start)
- [1. Authentication](#1-authentication)
  - [1.1 Register](#11-register)
  - [1.2 Log in](#12-log-in)
  - [1.3 Refresh tokens](#13-refresh-tokens)
  - [1.4 Log out](#14-log-out)
- [2. Users](#2-users)
  - [2.1 Get the account](#21-get-the-account)
  - [2.2 Change the password](#22-change-the-password)
  - [2.3 Delete the account](#23-delete-the-account)
- [3. CVs](#3-cvs)
  - [3.1 Upload a CV](#31-upload-a-cv)
  - [3.2 List CVs](#32-list-cvs)
  - [3.3 Get a CV file](#33-get-a-cv-file)
- [4. Search processes](#4-search-processes)
  - [4.1 Create a search process](#41-create-a-search-process)
  - [4.2 List search processes](#42-list-search-processes)
  - [4.3 Get a search process](#43-get-a-search-process)
  - [4.4 Update a search process](#44-update-a-search-process)
  - [4.5 Pause a search process](#45-pause-a-search-process)
  - [4.6 Resume a search process](#46-resume-a-search-process)
  - [4.7 Assign a CV](#47-assign-a-cv)
  - [4.8 Set the current configuration](#48-set-the-current-configuration)
  - [4.9 Delete a search process](#49-delete-a-search-process)
- [5. Configurations](#5-configurations)
  - [5.1 Create a configuration](#51-create-a-configuration)
  - [5.2 List configurations](#52-list-configurations)
  - [5.3 Get a configuration](#53-get-a-configuration)
- [6. Offers](#6-offers)
  - [6.1 List offers](#61-list-offers)
  - [6.2 Get an offer](#62-get-an-offer)
  - [6.3 Evaluate an offer](#63-evaluate-an-offer)
  - [6.4 Add an offer to favourites](#64-add-an-offer-to-favourites)
  - [6.5 Remove an offer from favourites](#65-remove-an-offer-from-favourites)
- [7. Analyses](#7-analyses)
  - [7.1 List analyses](#71-list-analyses)
  - [7.2 Analyze an offer](#72-analyze-an-offer)
- [Appendix A. Data models and enums](#appendix-a-data-models-and-enums)
  - [A.1 Enums](#a1-enums)
  - [A.2 Objects](#a2-objects)
  - [A.3 Resource relationships](#a3-resource-relationships)
- [Appendix B. Lifecycles](#appendix-b-lifecycles)
  - [B.1 Search process](#b1-search-process)
  - [B.2 Offer in a search process](#b2-offer-in-a-search-process)
- [Appendix C. AI integration](#appendix-c-ai-integration)
- [Appendix D. Global error table](#appendix-d-global-error-table)
- [Appendix E. End-to-end flow](#appendix-e-end-to-end-flow)
- [Appendix F. Changelog](#appendix-f-changelog)

---

## 0. General information

### 0.1 Introduction

JobLens is a REST backend for job searching. A user creates search processes, each with a search configuration, and JobLens collects job offers from Get on Board and scores them against that configuration. On request, it also generates an AI analysis of an offer, based on the process's active configuration and CV.

### 0.2 Base URL and format

- **Base URL (local):** `http://localhost:8080/api/v1`. It includes the API version. The port is Spring Boot's default, because the application configures no port. All endpoint paths in this document are relative to the base URL, for example `/auth/login`.
- **`$BASE_URL` in `curl` examples:** it stands for the base URL. Set it once with `export BASE_URL=http://localhost:8080/api/v1`. For another environment, this value is the only thing to change.
- **Production:** the API is also deployed at `https://joblens-api-62y8.onrender.com/api/v1`. To use it, set `export BASE_URL=https://joblens-api-62y8.onrender.com/api/v1`.
- **Versioning:** the API version is the `/v1` segment of the base URL. There is no version header.
- **Content types:** request and response bodies are JSON (`application/json`), except in these endpoints:
  - **Requests whose body is not JSON:**
    - `POST /cvs`: `multipart/form-data`, with the PDF file in the part named `file`.
  - **Responses whose body is not JSON:**
    - `GET /cvs/{publicId}`: `application/pdf`, the CV file. The `Content-Disposition` header is `inline` and carries the CV's original file name. For a name with non-ASCII characters, `filename` holds an ASCII version and `filename*` holds the exact name in UTF-8, for example `inline; filename="Curriculum.pdf"; filename*=UTF-8''Curr%C3%ADculum.pdf`.
  - **Successful responses with no body (status only):**
    - `POST /auth/register`
    - `POST /auth/logout`
    - `PUT /users/me/password`
    - `DELETE /users/me`
    - `DELETE /search-processes/{publicId}`
    - `PUT /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite`
    - `DELETE /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite`
- **CORS:** browser applications can call the API from the allowed origins, which are configured by whoever deploys the API. Allowed methods: `GET`, `POST`, `PUT`, `DELETE` and `OPTIONS`. Allowed request headers: `Authorization` and `Content-Type`. The browser can read the `Content-Disposition` response header (see [3.3](#33-get-a-cv-file)). A preflight request (`OPTIONS`) needs no access token. A request from an origin that is not allowed, preflight or not, gets `403 Forbidden` with the plain-text body `Invalid CORS request`, which does not follow the [error format](#04-error-format).

### 0.3 Authentication

JobLens uses two tokens:

- **Access token:** a JWT (JSON Web Token: a signed string). It authenticates requests to protected endpoints. It is valid for **15 minutes**.
- **Refresh token:** an opaque string (a value the client stores and sends back, but does not read). It is used only to get new tokens and to log out. It is valid for **7 days** from when it is issued.
- **Session:** a session starts with a login and is carried by a refresh token. Each refresh replaces that token with a new one, and the session continues. A session ends with a logout, or when its refresh token expires. A user can have several sessions at once, one per login.

Flow:

1. **Register** with `POST /auth/register`.
2. **Log in** with `POST /auth/login`. The response contains both tokens.
3. **Call protected endpoints** with the access token in this header:

   ```
   Authorization: Bearer {access_token}
   ```

4. **Refresh** with `POST /auth/refresh`. Refresh uses rotation: each call revokes the refresh token it receives and returns a new access token and a new refresh token. A revoked refresh token is never accepted again. If a client sends one, the server treats it as reuse and revokes every refresh token of that user, so all of the user's sessions must log in again. This also applies to a refresh token revoked by logout.
5. **Log out** with `POST /auth/logout`. It revokes the refresh token it receives. The access token stays valid until it expires.

A protected endpoint rejects the request with [`ACCESS_TOKEN_INVALID`](#appendix-d-global-error-table) when:

- the `Authorization` header is missing or does not start with `Bearer ` (case-sensitive);
- the access token is invalid or expired;
- the user of the access token no longer exists.

### 0.4 Error format

Errors return this JSON body:

| Field | Type | Description |
|---|---|---|
| `code` | string | Error code. See [Appendix D](#appendix-d-global-error-table). |
| `message` | string | Fixed English message of the code. It never contains internal details. |
| `path` | string | Request path, including the base path `/api/v1`. |
| `timestamp` | string | Time of the error. |
| `details` | array | Present only for `VALIDATION_ERROR`. One entry per failed rule, each with `field` (string) and `message` (string). A field can appear more than once. |

Example (`POST /auth/login` with an invalid email):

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

Endpoint error tables list only errors specific to that endpoint. Errors that can occur on any endpoint of a group are listed once, in Appendix D, with their scope in the 'Applies to' column.

### 0.5 Pagination

Only the offer listing of a search process (`GET /search-processes/{searchProcessPublicId}/offers`) is paginated.

Query parameters:

| Name | Type | Required | Default | Description |
|---|---|---|---|---|
| `page` | integer | No | `0` | Page number, 0-based. Minimum `0`. |
| `size` | integer | No | `20` | Page size. Minimum `1`, maximum `100`. |
| `sort` | string | No | `receivedAt,desc` | Format `<field>[,<direction>]`. Fields (case-sensitive): `receivedAt`, `publicationDate`, `score`. Direction: `asc` or `desc` (case-insensitive), default `desc`. |

Ties are broken first by `receivedAt` descending (unless it is the sorted field) and then by a fixed internal order, whatever the requested direction. So the order is always fully determined.

Response structure:

| Field | Type | Description |
|---|---|---|
| `content` | array | Items of this page. |
| `page` | integer | Requested page number, 0-based. |
| `size` | integer | Requested page size. The last page can hold fewer items. |
| `totalElements` | integer | Number of items in the whole listing. |
| `totalPages` | integer | Number of pages in the whole listing. |

```json
{
  "content": [],
  "page": 0,
  "size": 20,
  "totalElements": 0,
  "totalPages": 0
}
```

### 0.6 Conventions

- **Date and time:** timestamps are ISO-8601 strings in UTC, for example `2026-12-03T14:05:09.123456Z`. The fraction of seconds can be absent.
- **IDs:** the API identifies every resource by its `publicId`, a UUID (universally unique identifier) sent as a string, for example `8b1f3c2e-5d4a-4e7b-9c6f-2a1d0e9b7c34`. A field that references another resource ends in `PublicId`, for example `cvPublicId`.
- **Text length:** limits stated in characters (not those stated in bytes) count UTF-16 code units, so a character outside the Basic Multilingual Plane, for example an emoji, counts as 2.
- **HTTP methods:**
  - `GET` reads.
  - `POST` creates a resource or runs an action, for example `POST /search-processes/{publicId}/pause`.
  - `PUT` updates a resource or sets a value, for example `PUT /search-processes/{publicId}/cv/{cvPublicId}`.
  - `DELETE` deletes a resource or removes a value, for example `DELETE /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite`.

### 0.7 Access levels

- **Public:** every endpoint under `/auth/`. These endpoints need no access token.
- **Authenticated:** every other endpoint. These endpoints need an access token (see [0.3](#03-authentication)).

Ownership rules:

- A user sees and changes only their own data.
- CVs and search processes are looked up by `publicId` together with the authenticated user. Configurations, offers and analyses are always reached through a search process of that user.
- A CV assigned to a search process must belong to the same user. A configuration set as current must belong to the same search process.
- A resource that belongs to another user returns the same not-found error as a resource that does not exist.

### 0.8 Limits

| Limit | Value | Applies to |
|---|---|---|
| CV file size | 3 MB | `POST /cvs` |
| Upload request size | 4 MB | `POST /cvs` |
| CV file name length | 255 characters | `POST /cvs` |
| CV pages | 10 | `POST /cvs` |
| Text extracted from a CV | 20000 characters | `POST /cvs` |
| CVs per user | 10 | `POST /cvs` |
| Search processes per user | 5 | `POST /search-processes` |
| Manual evaluations per user | 20 per rolling 24 hours | `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/evaluations` |
| Analyses per user | 10 per rolling 24 hours | `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses` |
| Immediate ingestions per user | 5 per rolling 24 hours | Ingestion started by a search process's first configuration (see [Appendix B](#appendix-b-lifecycles)) |
| Offers sent to the AI per ingestion run | 20 per search process | Ingestion (see [Appendix B](#appendix-b-lifecycles)) |
| Offer description sent to the AI | First 6000 characters | Ingestion, manual evaluation and analysis (see [Appendix C](#appendix-c-ai-integration)) |
| CV text sent to the AI | First 8000 characters | Analysis (see [Appendix C](#appendix-c-ai-integration)) |
| Offer retention | 365 days | Offer cleanup (see [Appendix B](#appendix-b-lifecycles)) |

Page size bounds are in [0.5](#05-pagination). Field validation rules are in each endpoint's request body table.

How limits are counted:

- **Per-user counts (CVs, search processes):** the server counts what the user has stored. Deleting a search process frees a place.
- **Rolling 24 hours:** the window slides with time. Each counted request stops counting exactly 24 hours after it was counted. A new request is allowed while the user has fewer counted requests than the limit in the last 24 hours. Nothing resets at a fixed time of day.
- **Memory only:** the three 24-hour counters exist only in the memory of the running server. A server restart clears them, and each server instance keeps its own counters.
- **Manual evaluations and analyses:** a request counts only after it passes every other check of the endpoint, just before the AI call. It counts even if the AI call then fails. A request rejected for being over the limit does not count.
- **Immediate ingestions:** a run counts only when it is about to fetch offers (see [Appendix B](#appendix-b-lifecycles)). It counts even if fetching or scoring then fails. Over the limit, the run is skipped. The periodic ingestion still processes the search process.

### 0.9 Quick start

1. Register:

   ```bash
   curl -X POST $BASE_URL/auth/register \
     -H "Content-Type: application/json" \
     -d '{"email": "john.doe@example.com", "password": "S3cure-Passw0rd"}'
   ```

2. Log in and copy `accessToken` from the response:

   ```bash
   curl -X POST $BASE_URL/auth/login \
     -H "Content-Type: application/json" \
     -d '{"email": "john.doe@example.com", "password": "S3cure-Passw0rd"}'
   ```

3. Make the first authenticated call:

   ```bash
   curl -X GET $BASE_URL/users/me \
     -H "Authorization: Bearer {access_token}"
   ```

---

## 1. Authentication

### 1.1 Register

| Attribute | Detail |
|---|---|
| URL | `/auth/register` |
| Method | `POST` |
| Description | Creates a user account with an email and a password. |
| Access | Public |
| Headers | `Content-Type: application/json` |

#### Request body

| Field | Type | Required | Validation | Example |
|---|---|---|---|---|
| `email` | string | Yes | Not blank; well-formed email address; at most 255 characters | `"john.doe@example.com"` |
| `password` | string | Yes | Not blank; at least 8 characters; at most 72 bytes in UTF-8 | `"S3cure-Passw0rd"` |

```json
{
  "email": "john.doe@example.com",
  "password": "S3cure-Passw0rd"
}
```

#### Response `201 Created`

No response body.

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `email` or `password` breaks a rule in the Validation column of the request body. |
| 409 | `EMAIL_ALREADY_EXISTS` | An account with this email already exists. |

#### curl example

```bash
curl -X POST $BASE_URL/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email": "john.doe@example.com", "password": "S3cure-Passw0rd"}'
```

#### Notes

- The server stores `email` in lowercase, so `John.Doe@example.com` and `john.doe@example.com` are the same account: registering the second one returns `EMAIL_ALREADY_EXISTS`.

### 1.2 Log in

| Attribute | Detail |
|---|---|
| URL | `/auth/login` |
| Method | `POST` |
| Description | Authenticates a user by email and password and returns a new access token and a new refresh token. |
| Access | Public |
| Headers | `Content-Type: application/json` |

#### Request body

| Field | Type | Required | Validation | Example |
|---|---|---|---|---|
| `email` | string | Yes | Not blank; well-formed email address; at most 255 characters | `"john.doe@example.com"` |
| `password` | string | Yes | Not blank; at most 72 bytes in UTF-8 | `"S3cure-Passw0rd"` |

```json
{
  "email": "john.doe@example.com",
  "password": "S3cure-Passw0rd"
}
```

#### Response `200 OK`

Returns an `AuthResponse` (see [A.2](#authresponse)).

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9.eyJpc3MiOiJqb2JsZW5zIiwic3ViIjoiOGIxZjNjMmUtNWQ0YS00ZTdiLTljNmYtMmExZDBlOWI3YzM0IiwiaWF0IjoxNzk2MzA2NDAwLCJleHAiOjE3OTYzMDczMDB9.Xq2mV9cN4rT7yH1kL8pZ3wB6sD0fJ5gA2eU7iO4nR1c",
  "refreshToken": "q3Zr8YkT1mVbN0xWcH5sLpE2uJ9aFgD7iRoK4tSyX6w",
  "expiresInSeconds": 900
}
```

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `email` or `password` breaks a rule in the Validation column of the request body. |
| 401 | `INVALID_CREDENTIALS` | No account has this email, or the password is wrong. Both cases return the same response. |

#### curl example

```bash
curl -X POST $BASE_URL/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email": "john.doe@example.com", "password": "S3cure-Passw0rd"}'
```

#### Notes

- The email match is case-insensitive: `John.Doe@example.com` logs in the account registered as `john.doe@example.com`.
- A successful login does not revoke the user's earlier refresh tokens: it starts a new session (see [0.3](#03-authentication)).

### 1.3 Refresh tokens

| Attribute | Detail |
|---|---|
| URL | `/auth/refresh` |
| Method | `POST` |
| Description | Exchanges a refresh token for a new access token and a new refresh token (see [0.3](#03-authentication)). |
| Access | Public |
| Headers | `Content-Type: application/json` |

#### Request body

Request body: `RefreshTokenRequest` (see [A.2](#refreshtokenrequest)).

```json
{
  "refreshToken": "q3Zr8YkT1mVbN0xWcH5sLpE2uJ9aFgD7iRoK4tSyX6w"
}
```

#### Response `200 OK`

Returns an `AuthResponse` (see [A.2](#authresponse)).

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9.eyJpc3MiOiJqb2JsZW5zIiwic3ViIjoiOGIxZjNjMmUtNWQ0YS00ZTdiLTljNmYtMmExZDBlOWI3YzM0IiwiaWF0IjoxNzk2MzA3MDAwLCJleHAiOjE3OTYzMDc5MDB9.6tPi20BYwEpp_tXtETWlzQ90S1NYnSZbz2YXfUTHUZQ",
  "refreshToken": "hv5uld-dljPKD5CvFwFPoV8F-H1TzTjmw3syLkbvMOk",
  "expiresInSeconds": 900
}
```

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `refreshToken` is missing or blank. |
| 401 | `REFRESH_TOKEN_INVALID` | The refresh token was never issued, has expired or was already revoked. For the effect of a revoked token, see [0.3](#03-authentication). |

#### curl example

```bash
curl -X POST $BASE_URL/auth/refresh \
  -H "Content-Type: application/json" \
  -d '{"refreshToken": "q3Zr8YkT1mVbN0xWcH5sLpE2uJ9aFgD7iRoK4tSyX6w"}'
```

### 1.4 Log out

| Attribute | Detail |
|---|---|
| URL | `/auth/logout` |
| Method | `POST` |
| Description | Revokes a refresh token, which ends its session (see [0.3](#03-authentication)). |
| Access | Public |
| Headers | `Content-Type: application/json` |

#### Request body

Request body: `RefreshTokenRequest` (see [A.2](#refreshtokenrequest)).

```json
{
  "refreshToken": "hv5uld-dljPKD5CvFwFPoV8F-H1TzTjmw3syLkbvMOk"
}
```

#### Response `204 No Content`

No response body.

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `refreshToken` is missing or blank. |

#### curl example

```bash
curl -X POST $BASE_URL/auth/logout \
  -H "Content-Type: application/json" \
  -d '{"refreshToken": "hv5uld-dljPKD5CvFwFPoV8F-H1TzTjmw3syLkbvMOk"}'
```

#### Notes

- The request succeeds even when the refresh token was never issued, has expired or was already revoked. Unlike in [1.3](#13-refresh-tokens), an already revoked token does not revoke the user's other refresh tokens.

---

## 2. Users

### 2.1 Get the account

| Attribute | Detail |
|---|---|
| URL | `/users/me` |
| Method | `GET` |
| Description | Returns the account of the authenticated user. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Response `200 OK`

Returns a `UserResponse` (see [A.2](#userresponse)).

```json
{
  "publicId": "8b1f3c2e-5d4a-4e7b-9c6f-2a1d0e9b7c34",
  "email": "john.doe@example.com",
  "createdAt": "2026-12-03T13:55:12.345678Z",
  "updatedAt": "2026-12-03T13:55:12.345678Z"
}
```

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `USER_NOT_FOUND` | The account was deleted while the request was being handled. |

#### curl example

```bash
curl -X GET $BASE_URL/users/me \
  -H "Authorization: Bearer {access_token}"
```

### 2.2 Change the password

| Attribute | Detail |
|---|---|
| URL | `/users/me/password` |
| Method | `PUT` |
| Description | Replaces the password of the authenticated user, after checking the current one. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}`, `Content-Type: application/json` |

#### Request body

| Field | Type | Required | Validation | Example |
|---|---|---|---|---|
| `currentPassword` | string | Yes | Not blank; at most 72 bytes in UTF-8 | `"S3cure-Passw0rd"` |
| `newPassword` | string | Yes | Not blank; at least 8 characters; at most 72 bytes in UTF-8 | `"N3w-S3cure-Passw0rd"` |

```json
{
  "currentPassword": "S3cure-Passw0rd",
  "newPassword": "N3w-S3cure-Passw0rd"
}
```

#### Response `204 No Content`

No response body.

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `currentPassword` or `newPassword` breaks a rule in the Validation column of the request body. |
| 400 | `INVALID_CURRENT_PASSWORD` | `currentPassword` is not the password of the account. |
| 400 | `NEW_PASSWORD_SAME_AS_CURRENT` | `currentPassword` is correct and `newPassword` is exactly the same string. |
| 404 | `USER_NOT_FOUND` | The account was deleted while the request was being handled. |

#### curl example

```bash
curl -X PUT $BASE_URL/users/me/password \
  -H "Authorization: Bearer {access_token}" \
  -H "Content-Type: application/json" \
  -d '{"currentPassword": "S3cure-Passw0rd", "newPassword": "N3w-S3cure-Passw0rd"}'
```

#### Notes

- A successful change revokes every refresh token of the user, so all sessions end, including the one that made the request (see [0.3](#03-authentication)).
- Access tokens issued before the change stay valid until they expire.

### 2.3 Delete the account

| Attribute | Detail |
|---|---|
| URL | `/users/me` |
| Method | `DELETE` |
| Description | Deletes the account of the authenticated user and all its data, after checking its password. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}`, `Content-Type: application/json` |

#### Request body

| Field | Type | Required | Validation | Example |
|---|---|---|---|---|
| `password` | string | Yes | Not blank; at most 72 bytes in UTF-8 | `"N3w-S3cure-Passw0rd"` |

```json
{
  "password": "N3w-S3cure-Passw0rd"
}
```

#### Response `204 No Content`

No response body.

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `password` breaks a rule in the Validation column of the request body. |
| 400 | `INVALID_CURRENT_PASSWORD` | `password` is not the password of the account. Nothing is deleted. |
| 404 | `USER_NOT_FOUND` | The account was deleted while the request was being handled. |

#### curl example

```bash
curl -X DELETE $BASE_URL/users/me \
  -H "Authorization: Bearer {access_token}" \
  -H "Content-Type: application/json" \
  -d '{"password": "N3w-S3cure-Passw0rd"}'
```

#### Notes

- What the deletion removes is listed in [A.3](#a3-resource-relationships). After it, every access token of the user is rejected (see [0.3](#03-authentication)).

## 3. CVs

### 3.1 Upload a CV

| Attribute | Detail |
|---|---|
| URL | `/cvs` |
| Method | `POST` |
| Description | Stores a PDF file as a new CV of the authenticated user. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}`, `Content-Type: multipart/form-data` |

#### Request body

| Part | Type | Required | Validation | Example |
|---|---|---|---|---|
| `file` | file | Yes | A PDF file with a file name. Size, name length, page and text limits: see [0.8](#08-limits) | `john-doe-cv.pdf` |

#### Response `201 Created`

Returns a `CvResponse` (see [A.2](#cvresponse)).

```json
{
  "publicId": "3f6c9a1e-7b2d-4c8e-9a5f-1d2e3b4c5a69",
  "fileName": "john-doe-cv.pdf",
  "createdAt": "2026-12-03T14:02:31.482915Z"
}
```

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 400 | `CV_FILE_EMPTY` | The file has no content. |
| 400 | `CV_FILE_NAME_INVALID` | The file has no name, or its name is blank or longer than allowed. |
| 400 | `CV_FILE_INVALID_FORMAT` | The file does not start with the PDF signature (`%PDF-`), or it cannot be parsed as a PDF. |
| 400 | `CV_FILE_ENCRYPTED` | The PDF needs a password to be opened. |
| 400 | `CV_FILE_PAGE_COUNT_EXCEEDED` | The PDF has more pages than allowed. |
| 400 | `CV_FILE_WITHOUT_TEXT` | The text extracted from the PDF is empty or only whitespace. |
| 400 | `CV_FILE_TEXT_LENGTH_EXCEEDED` | The text extracted from the PDF, without leading or trailing whitespace, is longer than allowed. |
| 409 | `CV_LIMIT_EXCEEDED` | The user already has the maximum number of CVs. |

#### curl example

```bash
curl -X POST $BASE_URL/cvs \
  -H "Authorization: Bearer {access_token}" \
  -F "file=@john-doe-cv.pdf"
```

#### Notes

- The server checks the file content. It does not check the content type of the part or the file name extension.
- Each upload creates a new CV, even when the same file was uploaded before.

### 3.2 List CVs

| Attribute | Detail |
|---|---|
| URL | `/cvs` |
| Method | `GET` |
| Description | Returns all the CVs of the authenticated user, newest first. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Response `200 OK`

Returns an array of `CvResponse` (see [A.2](#cvresponse)). The array is empty when the user has no CVs.

```json
[
  {
    "publicId": "3f6c9a1e-7b2d-4c8e-9a5f-1d2e3b4c5a69",
    "fileName": "john-doe-cv.pdf",
    "createdAt": "2026-12-03T14:02:31.482915Z"
  }
]
```

#### curl example

```bash
curl -X GET $BASE_URL/cvs \
  -H "Authorization: Bearer {access_token}"
```

### 3.3 Get a CV file

| Attribute | Detail |
|---|---|
| URL | `/cvs/{publicId}` |
| Method | `GET` |
| Description | Returns the PDF file of one CV of the authenticated user. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `publicId` | string (UUID) | Identifier of the CV, from a `CvResponse`. |

#### Response `200 OK`

The body is the PDF file, byte for byte as it was uploaded. For the `Content-Type` and `Content-Disposition` headers, see [0.2](#02-base-url-and-format).

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `CV_NOT_FOUND` | No CV of the authenticated user has this `publicId` (see [0.7](#07-access-levels)). |

#### curl example

```bash
curl -X GET $BASE_URL/cvs/3f6c9a1e-7b2d-4c8e-9a5f-1d2e3b4c5a69 \
  -H "Authorization: Bearer {access_token}" \
  -o john-doe-cv.pdf
```

## 4. Search processes

### 4.1 Create a search process

| Attribute | Detail |
|---|---|
| URL | `/search-processes` |
| Method | `POST` |
| Description | Creates a search process for the authenticated user. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}`, `Content-Type: application/json` |

#### Request body

| Field | Type | Required | Validation | Example |
|---|---|---|---|---|
| `name` | string | Yes | Not blank; at most 255 characters, counting leading and trailing whitespace | `"Backend jobs"` |
| `description` | string | No | At most 2000 characters, counting leading and trailing whitespace | `"Java backend roles in Madrid"` |

```json
{
  "name": "Backend jobs",
  "description": "Java backend roles in Madrid"
}
```

#### Response `201 Created`

Returns a `SearchProcessResponse` (see [A.2](#searchprocessresponse)).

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

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `name` or `description` breaks a rule in the Validation column of the request body. |
| 409 | `SEARCH_PROCESS_LIMIT_REACHED` | The user already has the maximum number of search processes. |

#### curl example

```bash
curl -X POST $BASE_URL/search-processes \
  -H "Authorization: Bearer {access_token}" \
  -H "Content-Type: application/json" \
  -d '{"name": "Backend jobs", "description": "Java backend roles in Madrid"}'
```

### 4.2 List search processes

| Attribute | Detail |
|---|---|
| URL | `/search-processes` |
| Method | `GET` |
| Description | Returns all the search processes of the authenticated user, newest first. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Response `200 OK`

Returns an array of `SearchProcessResponse` (see [A.2](#searchprocessresponse)). The array is empty when the user has no search processes.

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

#### curl example

```bash
curl -X GET $BASE_URL/search-processes \
  -H "Authorization: Bearer {access_token}"
```

### 4.3 Get a search process

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{publicId}` |
| Method | `GET` |
| Description | Returns one search process of the authenticated user. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `publicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |

#### Response `200 OK`

Returns a `SearchProcessResponse` (see [A.2](#searchprocessresponse)).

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

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `publicId` (see [0.7](#07-access-levels)). |

#### curl example

```bash
curl -X GET $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d \
  -H "Authorization: Bearer {access_token}"
```

### 4.4 Update a search process

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{publicId}` |
| Method | `PUT` |
| Description | Replaces the name and the description of one search process of the authenticated user. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}`, `Content-Type: application/json` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `publicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |

#### Request body

| Field | Type | Required | Validation | Example |
|---|---|---|---|---|
| `name` | string | Yes | Not blank; at most 255 characters, counting leading and trailing whitespace | `"Java backend jobs"` |
| `description` | string | No | At most 2000 characters, counting leading and trailing whitespace | `"Java backend roles in Madrid or remote"` |

```json
{
  "name": "Java backend jobs",
  "description": "Java backend roles in Madrid or remote"
}
```

#### Response `200 OK`

Returns a `SearchProcessResponse` (see [A.2](#searchprocessresponse)).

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

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `name` or `description` breaks a rule in the Validation column of the request body. |
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `publicId` (see [0.7](#07-access-levels)). |

#### curl example

```bash
curl -X PUT $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d \
  -H "Authorization: Bearer {access_token}" \
  -H "Content-Type: application/json" \
  -d '{"name": "Java backend jobs", "description": "Java backend roles in Madrid or remote"}'
```

#### Notes

- Both fields are replaced. Omitting `description`, or sending it as `null`, removes the current description.

### 4.5 Pause a search process

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{publicId}/pause` |
| Method | `POST` |
| Description | Sets the status of one search process of the authenticated user to `PAUSED`. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `publicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |

#### Response `200 OK`

Returns a `SearchProcessResponse` (see [A.2](#searchprocessresponse)).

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

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `publicId` (see [0.7](#07-access-levels)). |

#### curl example

```bash
curl -X POST $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/pause \
  -H "Authorization: Bearer {access_token}"
```

### 4.6 Resume a search process

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{publicId}/resume` |
| Method | `POST` |
| Description | Sets the status of one search process of the authenticated user to `ACTIVE`. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `publicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |

#### Response `200 OK`

Returns a `SearchProcessResponse` (see [A.2](#searchprocessresponse)).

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

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `publicId` (see [0.7](#07-access-levels)). |

#### curl example

```bash
curl -X POST $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/resume \
  -H "Authorization: Bearer {access_token}"
```

### 4.7 Assign a CV

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{publicId}/cv/{cvPublicId}` |
| Method | `PUT` |
| Description | Assigns a CV of the authenticated user to one of their search processes. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `publicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |
| `cvPublicId` | string (UUID) | Identifier of the CV, from a `CvResponse`. |

#### Response `200 OK`

Returns a `SearchProcessResponse` (see [A.2](#searchprocessresponse)).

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

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `publicId` (see [0.7](#07-access-levels)). |
| 404 | `CV_NOT_FOUND` | No CV of the authenticated user has this `cvPublicId` (see [0.7](#07-access-levels)). |

#### curl example

```bash
curl -X PUT $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/cv/3f6c9a1e-7b2d-4c8e-9a5f-1d2e3b4c5a69 \
  -H "Authorization: Bearer {access_token}"
```

### 4.8 Set the current configuration

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{publicId}/configuration/{configurationPublicId}` |
| Method | `PUT` |
| Description | Sets the current configuration of one search process of the authenticated user. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `publicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |
| `configurationPublicId` | string (UUID) | Identifier of the configuration, from a `ConfigurationResponse`. |

#### Response `200 OK`

Returns a `SearchProcessResponse` (see [A.2](#searchprocessresponse)).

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

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `publicId` (see [0.7](#07-access-levels)). |
| 404 | `CONFIGURATION_NOT_FOUND` | No configuration of this search process has this `configurationPublicId` (see [0.7](#07-access-levels)). |

#### curl example

```bash
curl -X PUT $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/configuration/c4e2a7b9-1f3d-4b6a-8e5c-2d9f7a1b3c58 \
  -H "Authorization: Bearer {access_token}"
```

#### Notes

- Setting the first configuration of a process starts an immediate ingestion run (see [Ingestion](#ingestion)).

### 4.9 Delete a search process

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{publicId}` |
| Method | `DELETE` |
| Description | Deletes one search process of the authenticated user and its data. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `publicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |

#### Response `204 No Content`

No response body.

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `publicId` (see [0.7](#07-access-levels)). |

#### curl example

```bash
curl -X DELETE $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d \
  -H "Authorization: Bearer {access_token}"
```

#### Notes

- What the deletion removes is listed in [A.3](#a3-resource-relationships).

## 5. Configurations

### 5.1 Create a configuration

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/configurations` |
| Method | `POST` |
| Description | Creates a configuration in one search process of the authenticated user. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}`, `Content-Type: application/json` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |

#### Request body

| Field | Type | Required | Validation | Example |
|---|---|---|---|---|
| `name` | string | Yes | Not blank; at most 255 characters, counting leading and trailing whitespace | `"Java backend in Madrid"` |
| `description` | string | No | At most 2000 characters, counting leading and trailing whitespace | `"Mid-level backend roles with Java"` |
| `jobPosition` | string | Yes | Not blank; at most 255 characters, counting leading and trailing whitespace | `"Backend developer"` |
| `excludedKeywords` | string | No | Items separated by commas; at most 2000 characters, counting leading and trailing whitespace | `"PHP, .NET"` |
| `technologies` | string | No | Items separated by commas; at most 2000 characters, counting leading and trailing whitespace | `"Java, Spring Boot, PostgreSQL"` |
| `experience` | string | No | At most 100 characters, counting leading and trailing whitespace | `"3 years"` |
| `location` | string | No | At most 255 characters, counting leading and trailing whitespace | `"Madrid, Spain"` |
| `workMode` | string | No | A [Configuration work mode](#configuration-work-mode) value | `"HYBRID"` |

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

#### Response `201 Created`

Returns a `ConfigurationResponse` (see [A.2](#configurationresponse)).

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

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 400 | `VALIDATION_ERROR` | A field breaks a rule in the Validation column of the request body. |
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `searchProcessPublicId` (see [0.7](#07-access-levels)). |

#### curl example

```bash
curl -X POST $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/configurations \
  -H "Authorization: Bearer {access_token}" \
  -H "Content-Type: application/json" \
  -d '{"name": "Java backend in Madrid", "description": "Mid-level backend roles with Java", "jobPosition": "Backend developer", "excludedKeywords": "PHP, .NET", "technologies": "Java, Spring Boot, PostgreSQL", "experience": "3 years", "location": "Madrid, Spain", "workMode": "HYBRID"}'
```

#### Notes

- The new configuration does not become the current configuration of the search process; see [4.8](#48-set-the-current-configuration).

### 5.2 List configurations

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/configurations` |
| Method | `GET` |
| Description | Returns all the configurations of one search process of the authenticated user, newest first. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |

#### Response `200 OK`

Returns an array of `ConfigurationResponse` (see [A.2](#configurationresponse)). The array is empty when the search process has no configurations.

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

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `searchProcessPublicId` (see [0.7](#07-access-levels)). |

#### curl example

```bash
curl -X GET $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/configurations \
  -H "Authorization: Bearer {access_token}"
```

### 5.3 Get a configuration

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/configurations/{configurationPublicId}` |
| Method | `GET` |
| Description | Returns one configuration of one search process of the authenticated user. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |
| `configurationPublicId` | string (UUID) | Identifier of the configuration, from a `ConfigurationResponse`. |

#### Response `200 OK`

Returns a `ConfigurationResponse` (see [A.2](#configurationresponse)).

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

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `searchProcessPublicId` (see [0.7](#07-access-levels)). |
| 404 | `CONFIGURATION_NOT_FOUND` | No configuration of this search process has this `configurationPublicId` (see [0.7](#07-access-levels)). |

#### curl example

```bash
curl -X GET $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/configurations/c4e2a7b9-1f3d-4b6a-8e5c-2d9f7a1b3c58 \
  -H "Authorization: Bearer {access_token}"
```

## 6. Offers

### 6.1 List offers

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/offers` |
| Method | `GET` |
| Description | Returns one page of the offers of one search process of the authenticated user. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |

#### Query params

| Name | Type | Required | Default | Description |
|---|---|---|---|---|
| `favourite` | boolean | No | None | `true` returns only the favourite offers, `false` only the other ones. Without it, all the offers are returned. |

The endpoint also takes `page`, `size` and `sort` (see [0.5](#05-pagination)).

#### Response `200 OK`

Returns a page (see [0.5](#05-pagination)) whose `content` items are `OfferSummaryResponse` (see [A.2](#offersummaryresponse)).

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

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `searchProcessPublicId` (see [0.7](#07-access-levels)). |

#### curl example

```bash
curl -X GET "$BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/offers?sort=score,desc&page=0&size=20" \
  -H "Authorization: Bearer {access_token}"
```

### 6.2 Get an offer

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/offers/{offerPublicId}` |
| Method | `GET` |
| Description | Returns one offer of one search process of the authenticated user, with all its evaluations. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |
| `offerPublicId` | string (UUID) | Identifier of the offer, from an `OfferSummaryResponse`. |

#### Response `200 OK`

Returns an `OfferDetailResponse` (see [A.2](#offerdetailresponse)).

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

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `searchProcessPublicId` (see [0.7](#07-access-levels)). |
| 404 | `OFFER_NOT_FOUND` | The search process has not evaluated an offer with this `offerPublicId`. |

#### curl example

```bash
curl -X GET $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/offers/e7d3b1a5-6c2f-4e8d-9b4a-1f5c7e9d2a36 \
  -H "Authorization: Bearer {access_token}"
```

#### Notes

- A successful request marks the offer as read (see [B.2](#b2-offer-in-a-search-process)).

### 6.3 Evaluate an offer

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/evaluations` |
| Method | `POST` |
| Description | Scores one offer of one search process of the authenticated user with the process's current configuration, and saves the result as a new evaluation. |
| Access | Authenticated |
| Preconditions | The search process has a current configuration. |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |
| `offerPublicId` | string (UUID) | Identifier of the offer, from an `OfferSummaryResponse`. |

#### Response `201 Created`

Returns an `OfferEvaluationResponse` (see [A.2](#offerevaluationresponse)).

```json
{
  "configurationPublicId": "5b8f2d4c-9a1e-4c7b-8d3f-6e2a9c1b4f70",
  "configurationName": "Remote Java backend",
  "score": 72,
  "justification": "Pide Java y Spring Boot, pero la modalidad es híbrida en Madrid y no remota.",
  "evaluatedAt": "2026-12-03T14:32:18.906154Z"
}
```

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `searchProcessPublicId` (see [0.7](#07-access-levels)). |
| 404 | `OFFER_NOT_FOUND` | The search process has not evaluated an offer with this `offerPublicId`. |
| 409 | `SEARCH_PROCESS_WITHOUT_CONFIGURATION` | The search process has no current configuration. |
| 409 | `EVALUATION_ALREADY_EXISTS` | The search process already evaluated this offer with its current configuration. |
| 429 | `EVALUATION_LIMIT_EXCEEDED` | The user reached the manual evaluation limit (see [0.8](#08-limits)). |
| 503 | `EVALUATION_UNAVAILABLE` | The AI call failed (see [Appendix C](#appendix-c-ai-integration)). |

#### curl example

```bash
curl -X POST $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/offers/e7d3b1a5-6c2f-4e8d-9b4a-1f5c7e9d2a36/evaluations \
  -H "Authorization: Bearer {access_token}"
```

#### Notes

- For when an offer can be evaluated again, see the evaluation rule in [A.3](#a3-resource-relationships) and how to change the current configuration in [4.8](#48-set-the-current-configuration).

### 6.4 Add an offer to favourites

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite` |
| Method | `PUT` |
| Description | Marks one offer of one search process of the authenticated user as a favourite in that process. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |
| `offerPublicId` | string (UUID) | Identifier of the offer, from an `OfferSummaryResponse`. |

#### Response `204 No Content`

No response body.

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `searchProcessPublicId` (see [0.7](#07-access-levels)). |
| 404 | `OFFER_NOT_FOUND` | The search process has not evaluated an offer with this `offerPublicId`. |

#### curl example

```bash
curl -X PUT $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/offers/e7d3b1a5-6c2f-4e8d-9b4a-1f5c7e9d2a36/favourite \
  -H "Authorization: Bearer {access_token}"
```

### 6.5 Remove an offer from favourites

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite` |
| Method | `DELETE` |
| Description | Removes the favourite mark of one offer of one search process of the authenticated user. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |
| `offerPublicId` | string (UUID) | Identifier of the offer, from an `OfferSummaryResponse`. |

#### Response `204 No Content`

No response body.

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `searchProcessPublicId` (see [0.7](#07-access-levels)). |
| 404 | `OFFER_NOT_FOUND` | The search process has not evaluated an offer with this `offerPublicId`. |

#### curl example

```bash
curl -X DELETE $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/offers/e7d3b1a5-6c2f-4e8d-9b4a-1f5c7e9d2a36/favourite \
  -H "Authorization: Bearer {access_token}"
```

## 7. Analyses

### 7.1 List analyses

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses` |
| Method | `GET` |
| Description | Returns all the analyses of one offer of one search process of the authenticated user, newest first. |
| Access | Authenticated |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |
| `offerPublicId` | string (UUID) | Identifier of the offer, from an `OfferSummaryResponse`. |

#### Response `200 OK`

Returns an array of `AnalysisResponse` (see [A.2](#analysisresponse)). The array is empty when the offer has no analyses in the search process.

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

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `searchProcessPublicId` (see [0.7](#07-access-levels)). |
| 404 | `OFFER_NOT_FOUND` | The search process has not evaluated an offer with this `offerPublicId`. |

#### curl example

```bash
curl -X GET $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/offers/e7d3b1a5-6c2f-4e8d-9b4a-1f5c7e9d2a36/analyses \
  -H "Authorization: Bearer {access_token}"
```

### 7.2 Analyze an offer

| Attribute | Detail |
|---|---|
| URL | `/search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses` |
| Method | `POST` |
| Description | Analyzes one offer of one search process of the authenticated user with the process's current configuration and CV, and saves the result as a new analysis. |
| Access | Authenticated |
| Preconditions | The search process has a current configuration and a CV. |
| Headers | `Authorization: Bearer {access_token}` |

#### Path params

| Name | Type | Description |
|---|---|---|
| `searchProcessPublicId` | string (UUID) | Identifier of the search process, from a `SearchProcessResponse`. |
| `offerPublicId` | string (UUID) | Identifier of the offer, from an `OfferSummaryResponse`. |

#### Response `201 Created`

Returns an `AnalysisResponse` (see [A.2](#analysisresponse)).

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

#### Errors

| Status | Code | When it occurs |
|---|---|---|
| 404 | `SEARCH_PROCESS_NOT_FOUND` | No search process of the authenticated user has this `searchProcessPublicId` (see [0.7](#07-access-levels)). |
| 404 | `OFFER_NOT_FOUND` | The search process has not evaluated an offer with this `offerPublicId`. |
| 409 | `SEARCH_PROCESS_WITHOUT_CONFIGURATION` | The search process has no current configuration. |
| 409 | `SEARCH_PROCESS_WITHOUT_CV` | The search process has no CV. |
| 409 | `ANALYSIS_ALREADY_EXISTS` | The offer already has an analysis with the search process's current configuration and CV. |
| 429 | `ANALYSIS_LIMIT_EXCEEDED` | The user reached the analysis limit (see [0.8](#08-limits)). |
| 503 | `ANALYSIS_UNAVAILABLE` | The AI call failed (see [Appendix C](#appendix-c-ai-integration)). |

#### curl example

```bash
curl -X POST $BASE_URL/search-processes/9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d/offers/e7d3b1a5-6c2f-4e8d-9b4a-1f5c7e9d2a36/analyses \
  -H "Authorization: Bearer {access_token}"
```

---

## Appendix A. Data models and enums

### A.1 Enums

#### SearchProcessStatus

Field `status` of a [search process](#searchprocessresponse).

| Value | Meaning |
|---|---|
| `ACTIVE` | Ingestion collects offers for the process, if it has a current configuration. |
| `PAUSED` | Ingestion skips the process. Its offers stay available. Manual evaluations and analyses still work. |

#### Configuration work mode

Field `workMode` of a [configuration](#configurationresponse). `null` means no preference.

| Value | Meaning |
|---|---|
| `REMOTE` | The user wants remote work. |
| `HYBRID` | The user wants hybrid work. |
| `ONSITE` | The user wants on-site work. |

#### Offer work mode

Field `workMode` of an offer.

| Value | Meaning |
|---|---|
| `REMOTE` | The offer is fully remote, or remote from some countries only. |
| `HYBRID` | The offer is part remote, part on site. |
| `ONSITE` | The offer has no remote work. |
| `UNKNOWN` | Get on Board does not state the work mode. |

### A.2 Objects

This section lists JSON objects of the API, as the client sees them; they are not database entities. The response objects come first, and the only request body shared by two endpoints is in [Shared request objects](#shared-request-objects). In these response objects, "Required: No" means that the field can be `null`.

#### UserResponse

Returned by: `GET /users/me`.

| Field | Type | Required | Description |
|---|---|---|---|
| `publicId` | string (UUID) | Yes | Identifier of the account, generated by the server at registration. |
| `email` | string | Yes | Email of the account, as stored at registration (see [1.1](#11-register)). |
| `createdAt` | string (timestamp) | Yes | Time when the account was created, at registration. |
| `updatedAt` | string (timestamp) | Yes | Time of the last change to the account. It is set at registration and updated on each password change. |

#### AuthResponse

Returned by: `POST /auth/login` and `POST /auth/refresh`.

| Field | Type | Required | Description |
|---|---|---|---|
| `accessToken` | string | Yes | New access token, issued with this response (see [0.3](#03-authentication)). |
| `refreshToken` | string | Yes | New refresh token, issued with this response (see [0.3](#03-authentication)). |
| `expiresInSeconds` | integer | Yes | Lifetime of `accessToken`, in seconds, counted from when it was issued. |

#### SearchProcessResponse

Returned by:

- directly: `POST /search-processes`, `GET /search-processes/{publicId}`, `PUT /search-processes/{publicId}`, `POST /search-processes/{publicId}/pause`, `POST /search-processes/{publicId}/resume`, `PUT /search-processes/{publicId}/cv/{cvPublicId}` and `PUT /search-processes/{publicId}/configuration/{configurationPublicId}`;
- as the items of the array returned by `GET /search-processes`.

| Field | Type | Required | Description |
|---|---|---|---|
| `publicId` | string (UUID) | Yes | Identifier of the search process, generated by the server when the process is created. |
| `name` | string | Yes | Name given by the user. The server strips leading and trailing whitespace before storing it. |
| `description` | string | No | Description given by the user. The server strips leading and trailing whitespace before storing it. It stores `null` when the user sent none, an empty string or only whitespace. |
| `status` | [SearchProcessStatus](#searchprocessstatus) | Yes | Current status of the process. The transitions are in [B.1](#b1-search-process). |
| `currentConfigurationPublicId` | string (UUID) | No | Configuration that the process uses now. `null` until one is set. |
| `cvPublicId` | string (UUID) | No | CV assigned to the process. `null` until one is assigned. |
| `createdAt` | string (timestamp) | Yes | Time when the process was created. It never changes. |
| `updatedAt` | string (timestamp) | Yes | Time of the last change, including status, CV and configuration changes. |

#### ConfigurationResponse

Returned by:

- directly: `POST /search-processes/{searchProcessPublicId}/configurations` and `GET /search-processes/{searchProcessPublicId}/configurations/{configurationPublicId}`;
- as the items of the array returned by `GET /search-processes/{searchProcessPublicId}/configurations`.

| Field | Type | Required | Description |
|---|---|---|---|
| `publicId` | string (UUID) | Yes | Identifier of the configuration, generated by the server when the configuration is created. |
| `name` | string | Yes | Name given by the user. The server strips leading and trailing whitespace before storing it. |
| `description` | string | No | Description given by the user. The server strips leading and trailing whitespace before storing it. It stores `null` when the user sent none, an empty string or only whitespace. |
| `jobPosition` | string | Yes | Job title searched for. The server strips leading and trailing whitespace before storing it. Ingestion uses it as the search text on Get on Board. |
| `excludedKeywords` | string | No | Keywords that the user does not want in an offer, as a list separated by `, `. Before storing it, the server splits the value at each comma, strips leading and trailing whitespace from each item, drops empty items and drops repeated items, ignoring case and keeping the first one. It stores `null` when no item is left. |
| `technologies` | string | No | Technologies that the user wants, as a list separated by `, `. The server normalizes it in the same way as `excludedKeywords` before storing it. |
| `experience` | string | No | Experience level that the user wants, as free text. The server strips leading and trailing whitespace before storing it. It stores `null` when the user sent none, an empty string or only whitespace. |
| `location` | string | No | Location that the user wants, as free text. The server strips leading and trailing whitespace before storing it. It stores `null` when the user sent none, an empty string or only whitespace. |
| `workMode` | [Configuration work mode](#configuration-work-mode) | No | Work mode that the user wants, as sent by the user. |
| `createdAt` | string (timestamp) | Yes | Time when the configuration was created. |

#### CvResponse

Returned by:

- directly: `POST /cvs`;
- as the items of the array returned by `GET /cvs`.

| Field | Type | Required | Description |
|---|---|---|---|
| `publicId` | string (UUID) | Yes | Identifier of the CV, generated by the server when the CV is uploaded. |
| `fileName` | string | Yes | Name of the uploaded file, as the client sent it. The server does not change it. |
| `createdAt` | string (timestamp) | Yes | Time when the CV was uploaded. |

#### OfferSummaryResponse

An offer in a search process, with its current evaluation.

Returned by: as the items of the `content` array of the page returned by `GET /search-processes/{searchProcessPublicId}/offers`.

| Field | Type | Required | Description |
|---|---|---|---|
| `publicId` | string (UUID) | Yes | Identifier of the offer, generated by the server when it stores the offer. |
| `title` | string | Yes | Title of the offer, from Get on Board. |
| `technologies` | string | Yes | Technologies of the offer, from its Get on Board tags, as a list separated by `, `. An empty string when the offer has no tags. |
| `experience` | string | No | Experience level that the offer asks for, filled in by the AI (see [Appendix C](#appendix-c-ai-integration)). `null` when the offer does not state it. |
| `location` | string | No | Location of the offer, filled in by the AI (see [Appendix C](#appendix-c-ai-integration)). `null` when the offer does not state it. |
| `workMode` | [Offer work mode](#offer-work-mode) | Yes | Work mode of the offer. |
| `jobPlatform` | string | Yes | Platform the offer comes from. Always `Get on Board`. |
| `advertiser` | string | Yes | Company that published the offer. `Unknown` when Get on Board gives none. |
| `publicationDate` | string (timestamp) | Yes | Time when the offer was published on Get on Board. |
| `receivedAt` | string (timestamp) | Yes | Time when the current evaluation was saved. |
| `score` | number | Yes | `score` of the current evaluation (see [OfferEvaluationResponse](#offerevaluationresponse)). |
| `justification` | string | Yes | `justification` of the current evaluation (see [OfferEvaluationResponse](#offerevaluationresponse)). |
| `unread` | boolean | Yes | Read state of the current evaluation (see [B.2](#b2-offer-in-a-search-process)). |
| `configurationPublicId` | string (UUID) | Yes | Configuration used for the current evaluation. |
| `configurationName` | string | Yes | Name of that configuration. |
| `favourite` | boolean | Yes | Whether the offer is a favourite in this search process. |

#### OfferDetailResponse

An offer in a search process, with its current evaluation and all its evaluations.

Returned by: `GET /search-processes/{searchProcessPublicId}/offers/{offerPublicId}`.

| Field | Type | Required | Description |
|---|---|---|---|
| `publicId` | string (UUID) | Yes | As in [OfferSummaryResponse](#offersummaryresponse). |
| `title` | string | Yes | As in [OfferSummaryResponse](#offersummaryresponse). |
| `description` | string | Yes | Text of the offer, from Get on Board. |
| `url` | string | Yes | Public URL of the offer on Get on Board. |
| `technologies` | string | Yes | As in [OfferSummaryResponse](#offersummaryresponse). |
| `experience` | string | No | As in [OfferSummaryResponse](#offersummaryresponse). |
| `location` | string | No | As in [OfferSummaryResponse](#offersummaryresponse). |
| `workMode` | [Offer work mode](#offer-work-mode) | Yes | As in [OfferSummaryResponse](#offersummaryresponse). |
| `jobPlatform` | string | Yes | As in [OfferSummaryResponse](#offersummaryresponse). |
| `advertiser` | string | Yes | As in [OfferSummaryResponse](#offersummaryresponse). |
| `publicationDate` | string (timestamp) | Yes | As in [OfferSummaryResponse](#offersummaryresponse). |
| `receivedAt` | string (timestamp) | Yes | As in [OfferSummaryResponse](#offersummaryresponse). |
| `score` | number | Yes | As in [OfferSummaryResponse](#offersummaryresponse). |
| `justification` | string | Yes | As in [OfferSummaryResponse](#offersummaryresponse). |
| `configurationPublicId` | string (UUID) | Yes | As in [OfferSummaryResponse](#offersummaryresponse). |
| `configurationName` | string | Yes | As in [OfferSummaryResponse](#offersummaryresponse). |
| `favourite` | boolean | Yes | As in [OfferSummaryResponse](#offersummaryresponse). |
| `evaluations` | array of [OfferEvaluationResponse](#offerevaluationresponse) | Yes | All the evaluations of the offer in this search process, newest first. The first one is the current evaluation. |

#### OfferEvaluationResponse

One score of an offer in a search process, made with one configuration.

Returned by:

- directly: `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/evaluations`;
- nested: as the items of the `evaluations` array in the response of `GET /search-processes/{searchProcessPublicId}/offers/{offerPublicId}`.

| Field | Type | Required | Description |
|---|---|---|---|
| `configurationPublicId` | string (UUID) | Yes | Configuration used for the score. |
| `configurationName` | string | Yes | Name of that configuration. |
| `score` | number | Yes | From 0 to 100, given by the AI. Higher means a better match. |
| `justification` | string | Yes | Short explanation of the score, written by the AI, at most 500 characters. |
| `evaluatedAt` | string (timestamp) | Yes | Time when the evaluation was saved, by ingestion or by a manual evaluation. |

#### AnalysisResponse

One AI analysis of an offer in a search process, made with one configuration and one CV.

Returned by:

- directly: `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses`;
- as the items of the array returned by `GET /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses`.

| Field | Type | Required | Description |
|---|---|---|---|
| `configurationPublicId` | string (UUID) | Yes | Configuration used for the analysis. |
| `configurationName` | string | Yes | Name of that configuration. |
| `cvPublicId` | string (UUID) | Yes | CV used for the analysis. |
| `cvFileName` | string | Yes | File name of that CV. |
| `result` | [AnalysisResultResponse](#analysisresultresponse) | Yes | Text of the analysis, written by the AI. |
| `analyzedAt` | string (timestamp) | Yes | Time when the analysis was saved. |

#### AnalysisResultResponse

Returned by: nested, as the `result` field of [AnalysisResponse](#analysisresponse), in both endpoints that return it.

All fields are text written by the AI and are never blank.

| Field | Type | Required | Description |
|---|---|---|---|
| `relevance` | string | Yes | Why the offer matters, or not, for what the user is looking for, including whether its level fits the user. |
| `applicationTips` | string | Yes | What to highlight from the CV and how to approach the application. |
| `cvStrengths` | string | Yes | What in the CV matches what the offer asks for. |
| `cvGaps` | string | Yes | What the offer asks for that the CV does not show. |
| `cvSuggestions` | string | Yes | Concrete changes to adapt the CV to the offer. |

#### Shared request objects

##### RefreshTokenRequest

JSON request body of `POST /auth/refresh` and `POST /auth/logout`.

| Field | Type | Required | Validation | Description |
|---|---|---|---|---|
| `refreshToken` | string | Yes | Not blank | A refresh token from an [AuthResponse](#authresponse). |

### A.3 Resource relationships

| Resource | Contains | Rules |
|---|---|---|
| User | CVs, search processes, sessions | Deleting the account deletes its sessions, all its search processes with their contents, and all its CVs with their files. |
| CV | A PDF file | Belongs to one user. Any number of that user's search processes can use it. No endpoint deletes a single CV: CVs are deleted only with the account. |
| Search process | Configurations, evaluations of offers, favourites, analyses | Has at most one current configuration and at most one CV. Once set, neither can be removed, only replaced. Deleting the process deletes its configurations, evaluations, favourites and analyses. It keeps the CV and the offers themselves. |
| Configuration | Search criteria | Belongs to one search process. No endpoint changes or deletes it. Creating a configuration does not make it current. Earlier configurations stay as history. |
| Offer | Job offer data collected from Get on Board | Shared by all users: the same offer has the same `publicId` in every search process. A search process sees an offer only after it has evaluated it. A process has at most one evaluation of an offer per configuration. Only an evaluated offer can be a favourite or be analyzed. |
| Analysis | Text sections written by the AI | At most one per search process, offer, configuration and CV. Earlier analyses stay as history. |

## Appendix B. Lifecycles

### B.1 Search process

States: [`ACTIVE` and `PAUSED`](#searchprocessstatus).

| From | To | Trigger | Condition |
|---|---|---|---|
| Does not exist | `ACTIVE` | `POST /search-processes` | The user is under the search process limit (see [0.8](#08-limits)). |
| `ACTIVE` | `PAUSED` | `POST /search-processes/{publicId}/pause` | Always. |
| `PAUSED` | `ACTIVE` | `POST /search-processes/{publicId}/resume` | Always. |
| `PAUSED` | `PAUSED` | `POST /search-processes/{publicId}/pause` | Always. Nothing changes and the request succeeds. |
| `ACTIVE` | `ACTIVE` | `POST /search-processes/{publicId}/resume` | Always. Nothing changes and the request succeeds. |
| `ACTIVE` or `PAUSED` | Deleted | `DELETE /search-processes/{publicId}` | Always. |

No scheduler or background job changes the status of a search process, and every transition above is allowed.

### B.2 Offer in a search process

An offer in a search process has two independent flags:

- **Read state** (`unread` in the offer listing): it belongs to the current evaluation, which is the newest one. A new evaluation starts unread.
- **Favourite** (`favourite`): it belongs to the offer in that process.

| From | To | Trigger | Condition |
|---|---|---|---|
| Not in the process | Unread | Ingestion | See "Ingestion" below. |
| Unread | Read | `GET /search-processes/{searchProcessPublicId}/offers/{offerPublicId}` | The request succeeds (200), whatever the process status. A failed request changes nothing. |
| Read or unread | Unread | `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/evaluations` | The process has a current configuration and no evaluation of the offer with it, and the AI call succeeds. The new evaluation becomes the current one. |
| Not favourite | Favourite | `PUT /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite` | Always. On a favourite offer, nothing changes and the request succeeds. |
| Favourite | Not favourite | `DELETE /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite` | Always. |
| In the process | Deleted | `DELETE /search-processes/{publicId}` or offer cleanup | See "Offer cleanup" below. |

No endpoint marks an offer as unread directly. Listing offers does not change their read state.

#### Ingestion

Ingestion collects offers from Get on Board for one search process and scores them with AI. It runs in the background, so no client request waits for it, and it never returns an error to a client.

- **Immediate run:** starts when a search process gets its first current configuration, after the request that sets it completes. It is counted against a per-user limit (see [0.8](#08-limits)). Setting a different configuration later does not start one.
- **Periodic run:** processes every `ACTIVE` search process, one after another. The first cycle starts 1 minute after the server starts. Each next cycle starts 6 hours after the previous one ends.

These schedules describe the default configuration, where ingestion is enabled.

A run does nothing for a `PAUSED` process (see [A.1](#searchprocessstatus)), or when the process has no current configuration or already has a run in progress. Otherwise, it:

1. Searches Get on Board with the configuration's `jobPosition`. The search also uses the country in `location`, when JobLens recognizes one, and whether `workMode` is `REMOTE`.
2. Drops offers whose work mode differs from the configuration's `workMode`, when it is set. Offers with work mode `UNKNOWN` are dropped too.
3. Skips offers without a publication date and offers that the process has already evaluated with any configuration. So setting a new configuration does not score existing offers again: use the manual evaluation.
4. Scores the other offers with the current configuration, up to the per-run limit (see [0.8](#08-limits)). It waits 15 seconds between offers.

If normalizing or scoring an offer fails, that offer is left out of the process, and a later run tries it again.

#### Offer cleanup

Every day at 04:00 (server time), the server deletes stale offers. This schedule describes the default configuration, where the cleanup is enabled. An offer is stale when JobLens stored it longer ago than the retention period (see [0.8](#08-limits)) and no search process evaluated it during that period. The publication date plays no part. Deleting an offer also deletes its evaluations, favourites and analyses in every search process.

## Appendix C. AI integration

JobLens uses AI through **Groq**, an external LLM (large language model) provider. Only the server calls Groq; clients never do.

| Feature | When it runs | Data sent to Groq |
|---|---|---|
| Offer normalization | During ingestion, once for each new offer, before JobLens stores it | Offer data from Get on Board only: title, work mode, technologies, description, seniority, countries and regions. No user data. The answer fills in the offer's `experience` and `location`. |
| Offer scoring | During ingestion, and on manual evaluation | The offer's title, technologies, experience, location, work mode and description. The configuration's `jobPosition`, `description`, `technologies`, `excludedKeywords`, `experience`, `location` and `workMode`. |
| Offer analysis | On `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses` | The same offer data as scoring, plus the company name. The same configuration fields as scoring. **The text extracted from the search process's CV.** |

What leaves JobLens:

- **CV text:** the text extracted from the CV is sent to Groq only for analyses. The PDF file itself is never sent.
- **Offer text:** offer descriptions are sent for all three features.
- **Not sent:** the user's email and password, and the names of search processes, configurations and CVs.
- **Truncation:** long texts are cut before they are sent (see [0.8](#08-limits)).

What the client observes:

- **Language:** the AI is instructed to write justifications and analyses in Spanish. The server does not enforce the language.
- **Synchronous calls:** manual evaluation and analysis answer only after the AI call ends.
- **Timeouts:** each call to Groq has a 30-second connection timeout and a 30-second read timeout.
- **Retries:** when Groq answers that it is rate-limited (HTTP 429), the server tries again, up to 3 attempts in total. It waits for the time that Groq gives. When Groq gives no time, it waits 2 seconds before the second attempt and 4 seconds before the third. If Groq asks for a wait longer than 30 seconds, the server stops and the call fails. Other Groq errors are not retried.
- **Failures:** the call fails if Groq times out, returns an error, or returns an answer that the server cannot use: an incomplete answer, invalid JSON, a missing or blank field, a score outside its range, or a justification that is too long (see [A.2](#offerevaluationresponse)). Then:
  - manual evaluation answers [`EVALUATION_UNAVAILABLE`](#appendix-d-global-error-table), and analysis answers [`ANALYSIS_UNAVAILABLE`](#appendix-d-global-error-table). Nothing is saved, and the client can try again;
  - during ingestion, see [Appendix B](#appendix-b-lifecycles).
- **No caching:** every manual evaluation and analysis makes a new AI call.

## Appendix D. Global error table

| Code | Status | Meaning | Applies to |
|---|---|---|---|
| `ACCESS_TOKEN_INVALID` | 401 | The request has no valid access token (see [0.3](#03-authentication)). | Protected endpoints |
| `INVALID_REQUEST_BODY` | 400 | The body is missing, is not valid JSON, or a value has the wrong JSON type or is not a valid enum value. | Endpoints with a JSON body |
| `UNSUPPORTED_MEDIA_TYPE` | 415 | The `Content-Type` is not the one the endpoint accepts (see [0.2](#02-base-url-and-format)). The response has an `Accept` header with the accepted types. | Endpoints with a request body |
| `MISSING_REQUEST_PART` | 400 | A required part of the multipart form is missing. | Endpoints with a multipart body |
| `CV_FILE_SIZE_EXCEEDED` | 413 | The uploaded file or the whole upload request is larger than allowed (see [0.8](#08-limits)). | Endpoints with a multipart body |
| `INVALID_REQUEST_PARAMETER` | 400 | A path or query parameter has the wrong format or is out of range. | Endpoints with path or query parameters |
| `INTERNAL_ERROR` | 500 | An unexpected server error occurred. | Any endpoint |
| `VALIDATION_ERROR` | 400 | A request body field breaks a validation rule (see [0.4](#04-error-format)). | Endpoint-specific |
| `INVALID_CURRENT_PASSWORD` | 400 | The current password sent in the request is wrong. | Endpoint-specific |
| `NEW_PASSWORD_SAME_AS_CURRENT` | 400 | The new password is the same as the current one. | Endpoint-specific |
| `CV_FILE_EMPTY` | 400 | The uploaded file is empty. | Endpoint-specific |
| `CV_FILE_NAME_INVALID` | 400 | The file name is missing or invalid (see [0.8](#08-limits)). | Endpoint-specific |
| `CV_FILE_INVALID_FORMAT` | 400 | The uploaded file is not a valid PDF. | Endpoint-specific |
| `CV_FILE_ENCRYPTED` | 400 | The PDF is password-protected. | Endpoint-specific |
| `CV_FILE_PAGE_COUNT_EXCEEDED` | 400 | The PDF has more pages than allowed (see [0.8](#08-limits)). | Endpoint-specific |
| `CV_FILE_WITHOUT_TEXT` | 400 | The PDF has no text. | Endpoint-specific |
| `CV_FILE_TEXT_LENGTH_EXCEEDED` | 400 | The text of the PDF is longer than allowed (see [0.8](#08-limits)). | Endpoint-specific |
| `INVALID_CREDENTIALS` | 401 | The email or the password is wrong. | Endpoint-specific |
| `REFRESH_TOKEN_INVALID` | 401 | The refresh token is unknown, expired or revoked. | Endpoint-specific |
| `USER_NOT_FOUND` | 404 | The account of the access token was deleted while the request was being handled. | Endpoint-specific |
| `CV_NOT_FOUND` | 404 | The CV does not exist. | Endpoint-specific |
| `SEARCH_PROCESS_NOT_FOUND` | 404 | The search process does not exist. | Endpoint-specific |
| `CONFIGURATION_NOT_FOUND` | 404 | The configuration does not exist or belongs to another search process. | Endpoint-specific |
| `OFFER_NOT_FOUND` | 404 | The offer does not exist, or the search process has not evaluated it. | Endpoint-specific |
| `EMAIL_ALREADY_EXISTS` | 409 | An account with this email already exists. | Endpoint-specific |
| `CV_LIMIT_EXCEEDED` | 409 | The user already has the maximum number of CVs. | Endpoint-specific |
| `SEARCH_PROCESS_LIMIT_REACHED` | 409 | The user already has the maximum number of search processes. | Endpoint-specific |
| `SEARCH_PROCESS_WITHOUT_CONFIGURATION` | 409 | The search process has no current configuration. | Endpoint-specific |
| `SEARCH_PROCESS_WITHOUT_CV` | 409 | The search process has no CV. | Endpoint-specific |
| `EVALUATION_ALREADY_EXISTS` | 409 | The search process already evaluated this offer with its current configuration. | Endpoint-specific |
| `ANALYSIS_ALREADY_EXISTS` | 409 | The offer already has an analysis with the search process's current configuration and CV. | Endpoint-specific |
| `EVALUATION_LIMIT_EXCEEDED` | 429 | The user reached the manual evaluation limit. | Endpoint-specific |
| `ANALYSIS_LIMIT_EXCEEDED` | 429 | The user reached the analysis limit. | Endpoint-specific |
| `EVALUATION_UNAVAILABLE` | 503 | The AI call failed (see [Appendix C](#appendix-c-ai-integration)). | Endpoint-specific |
| `ANALYSIS_UNAVAILABLE` | 503 | The AI call failed (see [Appendix C](#appendix-c-ai-integration)). | Endpoint-specific |

## Appendix E. End-to-end flow

This appendix lists the calls a client makes to go from a new account to offers, evaluations and analyses, in one valid order (other orders are possible), and each step links to the section that documents it.

| Step | Action | Endpoint | Requires | Produces |
|---|---|---|---|---|
| 1 | Register ([1.1](#11-register)) | `POST /auth/register` | Nothing. Mandatory for step 2. | The account used in step 2. |
| 2 | Log in ([1.2](#12-log-in)) | `POST /auth/login` | Step 1. Mandatory for every later step. | `accessToken` and `refreshToken`. |
| 3 | Upload a CV ([3.1](#31-upload-a-cv)) | `POST /cvs` | Step 2. Optional; mandatory for steps 7 and 12. | `publicId` of the CV. |
| 4 | Create a search process ([4.1](#41-create-a-search-process)) | `POST /search-processes` | Step 2. Mandatory for steps 5 to 12. | `publicId` of the search process. |
| 5 | Create a configuration ([5.1](#51-create-a-configuration)) | `POST /search-processes/{searchProcessPublicId}/configurations` | Step 4. Mandatory for step 6. | `publicId` of the configuration. |
| 6 | Set the current configuration ([4.8](#48-set-the-current-configuration)) | `PUT /search-processes/{publicId}/configuration/{configurationPublicId}` | Steps 4 and 5. Mandatory for steps 10 and 12; without it, steps 8, 9 and 11 find no offers (an empty page and `OFFER_NOT_FOUND`). | The first ingestion run, which adds offers to the search process in the background (see [Ingestion](#ingestion)). |
| 7 | Assign a CV ([4.7](#47-assign-a-cv)) | `PUT /search-processes/{publicId}/cv/{cvPublicId}` | Steps 3 and 4. Optional; mandatory for step 12. | Nothing used later. |
| 8 | List offers ([6.1](#61-list-offers)) | `GET /search-processes/{searchProcessPublicId}/offers` | Step 4; offers exist only after step 6. Mandatory for steps 9 to 12. | `publicId` of each offer. |
| 9 | Get an offer ([6.2](#62-get-an-offer)) | `GET /search-processes/{searchProcessPublicId}/offers/{offerPublicId}` | Step 8. Optional. | Nothing used later. |
| 10 | Evaluate an offer ([6.3](#63-evaluate-an-offer)) | `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/evaluations` | Steps 6 and 8, with a current configuration that has not yet evaluated that offer (see [6.3](#63-evaluate-an-offer)). Optional. | Nothing used later. |
| 11 | Add an offer to favourites ([6.4](#64-add-an-offer-to-favourites)) | `PUT /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/favourite` | Step 8. Optional. | Nothing used later. |
| 12 | Analyze an offer ([7.2](#72-analyze-an-offer)) | `POST /search-processes/{searchProcessPublicId}/offers/{offerPublicId}/analyses` | Steps 6, 7 and 8. Optional. | Nothing used later. |
| 13 | Refresh tokens ([1.3](#13-refresh-tokens)) | `POST /auth/refresh` | The `refreshToken` from step 2 or from an earlier step 13. Optional (see [0.3](#03-authentication)). | New `accessToken` and `refreshToken`. |
| 14 | Log out ([1.4](#14-log-out)) | `POST /auth/logout` | The `refreshToken` from step 2 or 13. Optional. | Nothing used later. |

## Appendix F. Changelog

| Version | Date | Change |
|---|---|---|
| 0.0.1-SNAPSHOT | 2026-12-03 | Initial documentation |
