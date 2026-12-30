# API Reference

Base URL: `https://api.{domain}/v1`

All endpoints require `Authorization: Bearer {accessToken}` unless marked **public**.

Endpoints marked `ai_agent` also accept `X-API-Key: {key}` in place of the Bearer header, or an API key's own JWT via `Authorization: Bearer {bearerToken}` — see [API keys](#api-keys).

Responses are `application/json`. Errors follow the standard error envelope below.

---

## Error envelope

```json
{
  "error": {
    "code": "INVALID_STATUS_TRANSITION",
    "message": "Cannot transition from 'CANCELLED' to 'SCHEDULED'",
    "status": 409,
    "timestamp": "2024-01-15T10:30:00Z"
  }
}
```

### Common HTTP status codes

| Code  | Meaning                                                   |
|-------|-----------------------------------------------------------|
| `200` | Success                                                   |
| `201` | Created                                                   |
| `400` | Validation error — see `error.message` for field details  |
| `401` | Missing or invalid JWT                                    |
| `403` | Authenticated but insufficient role                       |
| `404` | Resource not found                                        |
| `409` | Conflict — duplicate resource or invalid state transition |
| `429` | Rate limit exceeded                                       |
| `500` | Internal server error                                     |

---

## Role reference

| Badge       | Role                                                                                                                                                     |
|-------------|----------------------------------------------------------------------------------------------------------------------------------------------------------|
| `admin`     | Admin                                                                                                                                                    |
| `marketer`  | Marketer                                                                                                                                                 |
| `supporter` | Interview supporter                                                                                                                                      |
| `candidate` | Candidate                                                                                                                                                |
| `reviewer`  | Question reviewer: approves or rejects question proposals; reads questions and clients |
| `ai_agent`  | MCP-capable AI client authenticated via `X-API-Key` or an API key's bearer JWT, resolved to the issuing supporter's identity — see [API keys](#api-keys) |

---

## Authentication

### `POST /auth/login` · public

Authenticate and receive tokens.

**Request**
```json
{
  "email": "user@example.com",
  "password": "string"
}
```

**Response `200`**
```json
{
  "accessToken": "eyJ...",
  "refreshToken": "eyJ...",
  "roles": ["supporter", "reviewer"],
  "expiresIn": 3600
}
```

`roles` lists every role the user holds, lowercase, in the order `candidate`, `marketer`, `supporter`, `admin`, `reviewer`. A user can hold several (for example a supporter who also reviews proposed questions); `candidate` is never combined with another. The access token's `authorities` claim carries the same roles as `ROLE_SUPPORTER`, `ROLE_REVIEWER`, and so on, and every role check accepts any one of them. The web app shows one role's pages at a time and lets the user switch. Roles an admin changes apply at the user's next login.

---

### `POST /auth/refresh` · public

Rotate access token using a valid refresh token.

**Request**
```json
{ "refreshToken": "eyJ..." }
```

**Response `200`**
```json
{ "accessToken": "eyJ...", "expiresIn": 3600 }
```

---

### `POST /auth/logout` · all roles

Invalidate the current refresh token. Access token expires naturally after TTL.

**Query param:** `refreshToken` (optional)

**Response `204`** No content.

---

### `GET /auth/me` · all roles

Returns full profile details for the authenticated user (real `id`, `name`, `email`, `roles`, `active`, `createdAt`) — used to enrich a client session with the real user id instead of an email-as-id placeholder.

**Response `200`**
```json
{
  "id": "uuid",
  "name": "string",
  "email": "string",
  "roles": ["supporter"],
  "active": true,
  "createdAt": "2024-01-15T10:00:00Z"
}
```

---

### `PATCH /auth/me` · all roles

Partially updates the authenticated user's own `name`/`email`. Role and active status can only be changed by an admin via `PATCH /users/:id`.

**Request** (all fields optional)
```json
{
  "name": "string",
  "email": "string"
}
```

Returns `409` if the email is already in use by another user.

**Response `200`** — returns updated profile (same shape as `GET /auth/me`).

---

## API keys

Lets a supporter issue a key an MCP-capable AI client (Claude Desktop, claude.ai, Perplexity) can use to call this API directly during a live interview, in place of a JWT. A key resolves to its issuing supporter's identity but carries only the `ai_agent` role — never the supporter's own role — so it can reach the `ai_agent`-marked endpoints above regardless of what the supporter could otherwise do, and nothing else.

Issuance returns two forms of the same key: `key` (raw, for `X-API-Key`) and `bearerToken` (a JWT wrapping the same key's id, for `Authorization: Bearer` — the transport hosted MCP connector UIs that only expose a bearer-token field, like Perplexity's, expect). Use whichever your client supports; both authenticate identically.

### `POST /api-keys` · `admin` `supporter`

Issue a new key, owned by the caller.

**Request**
```json
{
  "name": "Claude Desktop",
  "expiresInDays": 90
}
```

`expiresInDays` optional — defaults to `90`, capped at `180`.

**Response `201`**
```json
{
  "id": "uuid",
  "name": "Claude Desktop",
  "keyPrefix": "aik_XXXXXXXX",
  "key": "aik_...",
  "bearerToken": "eyJhbGciOiJIUzI1NiJ9...",
  "expiresAt": "2026-11-10T00:00:00Z",
  "createdAt": "2026-08-12T00:00:00Z"
}
```

`key` and `bearerToken` are two transports for the same credential — returned exactly once, in this response, and never retrievable again. `key` is the raw, plaintext key for the `X-API-Key` header; only its SHA-256 hash is persisted. `bearerToken` is a JWT wrapping this key's id for the `Authorization: Bearer` header; it isn't persisted at all — it's self-verifying and re-checked against this row (for revocation) on every request.

---

### `GET /api-keys` · `admin` `supporter`

List the caller's own keys.

**Response `200`**
```json
[
  {
    "id": "uuid",
    "name": "Claude Desktop",
    "keyPrefix": "aik_XXXXXXXX",
    "scope": "AI_AGENT",
    "revoked": false,
    "revokedAt": null,
    "expiresAt": "2026-11-10T00:00:00Z",
    "lastUsedAt": "2026-08-12T09:30:00Z",
    "createdAt": "2026-08-12T00:00:00Z"
  }
]
```

Never includes the hash or raw key.

---

### `DELETE /api-keys/:id` · `admin` `owner`

Soft-revokes a key (`revoked = true`, `revokedAt` set) so it can no longer authenticate. Owner or admin — an admin can kill a leaked key even if the owning supporter is unavailable.

**Response `204`** No content.

---

## OAuth clients

For MCP connectors that sign in over OAuth and ask for a client ID and secret. Connectors that register themselves (Claude, ChatGPT) need none of this: they find IMS's authorization server from the MCP URL. See [security.md, MCP over OAuth](security.md#mcp-over-oauth).

### `POST /oauth-clients` · `admin` `supporter`

Create a client owned by the caller. Only its owner can sign in through it.

**Request**
```json
{
  "name": "My agent connector",
  "redirectUris": ["https://agent.example.com/oauth/callback"]
}
```

`redirectUris`: 1 to 5, each HTTPS or HTTP to localhost, exactly as the connector sends it (its documentation gives it). `400` otherwise.

**Response `201`**
```json
{
  "id": "uuid",
  "name": "My agent connector",
  "clientId": "ims_...",
  "clientSecret": "...",
  "redirectUris": ["https://agent.example.com/oauth/callback"],
  "authorizationServer": "https://ims-api.catuns.xyz",
  "createdAt": "2026-12-23T00:00:00Z"
}
```

`clientSecret` is returned exactly once; IMS keeps a BCrypt hash. The client authenticates with `client_secret_basic` or `client_secret_post`, uses PKCE, and gets the `mcp` scope.

---

### `GET /oauth-clients` · `admin` `supporter`

The caller's own clients, as above without `clientSecret` and `authorizationServer`.

---

### `DELETE /oauth-clients/:id` · `admin` `owner`

Deletes the client with its grants and consents. Its access and refresh tokens stop working at once.

**Response `204`** No content. `404` for an unknown ID or a dynamically registered client.

---

## OAuth sign-in and connected apps

The web app's side of MCP connector sign-in and consent, and the apps a user has connected. See [security.md, MCP over OAuth](security.md#mcp-over-oauth).

### `POST /oauth-handoffs` · `admin` `supporter`

A handoff code that signs the caller in to IMS's OAuth session, in the browser IMS sent to the web app's `/oauth/continue?request=<id>`. The web app sends the browser on to `/oauth2/handoff?code=<code>`.

**Request**
```json
{ "request": "<id from /oauth/continue>" }
```

**Response `201`**
```json
{
  "code": "...",
  "expiresIn": 60,
  "handoffUrl": "https://ims-api.catuns.xyz/oauth2/handoff?code=..."
}
```

Send the browser to `handoffUrl`: it is on IMS's public URL (`IMS_PUBLIC_URL`), the host whose session started the sign-in, so the browser brings that session's cookie. Single-use, and valid only in the browser session that was sent out with `request`. `400` for a malformed request ID; `403` for other roles, API keys and MCP tokens.

---

### `GET /oauth-apps/:clientId` · `admin` `supporter`

What the consent page shows about a client asking for access.

**Response `200`**
```json
{
  "clientId": "...",
  "name": "Claude",
  "redirectHosts": ["claude.ai"],
  "preRegistered": false,
  "authorizeUrl": "https://ims-api.catuns.xyz/oauth2/authorize"
}
```

A self-registered client chose its own `name`; `redirectHosts` says where the user returns. The consent forms post to `authorizeUrl`, on IMS's public URL like `handoffUrl`. `404` for an unknown client.

---

### `GET /oauth-connections` · `admin` `supporter`

Apps holding a live grant for the caller, most recently used first.

**Response `200`**
```json
[
  {
    "clientId": "...",
    "name": "Claude",
    "scopes": ["mcp"],
    "preRegistered": false,
    "connectedAt": "2026-12-23T22:53:06Z",
    "lastTokenAt": "2026-12-23T23:53:01Z"
  }
]
```

`lastTokenAt`: when the app last got an access token, at sign-in or refresh.

---

### `DELETE /oauth-connections/:clientId` · `admin` `supporter`

Disconnects an app: deletes the caller's grants and consent for it. Its tokens stop working at once, and connecting again asks for consent. The client stays; delete a pre-registered one with `DELETE /oauth-clients/:id`.

**Response `204`** No content. `404` if the caller has no connection to it.

---

## MCP server

An [MCP](https://modelcontextprotocol.io) server (Spring AI, SSE transport) mounted alongside the REST API, for hosted connectors (Claude, ChatGPT, Perplexity) to call the backend live from a chat instead of a human clicking through the dashboard. Authenticated like any `ai_agent` REST call: an OAuth access token from IMS's authorization server (connectors that do OAuth find it from the `401`; see [security.md, MCP over OAuth](security.md#mcp-over-oauth)), or an API key, `X-API-Key` or its `bearerToken` (see [API keys](#api-keys)).

| Endpoint          | Purpose                                                          |
|--------------------|-------------------------------------------------------------------|
| `GET /mcp/sse`      | Opens the SSE connection; the client lists tools over it.       |
| `POST /mcp/message` | Tool-call request/response channel paired with an SSE session.  |

Both endpoints sit behind the same security chain as the rest of the API — an unauthenticated or invalid-credential connection attempt gets `401`, before any tool is listed.

Each tool is a thin adapter straight onto the existing service layer, in-process — no internal HTTP hop — so `@PreAuthorize` enforcement and per-item partial-success behavior are identical to the equivalent REST call. The surface is deliberately narrow: lookups plus question-capture only. Delete/unlink, question update, status transitions, feedback, and user/client mutation are not exposed as tools.

### Lookup tools (read-only)

| Tool                    | Equivalent REST call                       | Notes                                                                 |
|--------------------------|---------------------------------------------|------------------------------------------------------------------------|
| `search_clients`         | `GET /clients`                             | Free-text on name/industry, or omit for most-recently-active. Capped at 20. |
| `search_candidates`      | `GET /users/lookup?role=CANDIDATE`         | Name search. Capped at 20.                                             |
| `search_sessions`        | `GET /sessions`                            | Free-text + optional `status`/`clientId`/`round`/`scheduledFrom`/`scheduledTo`. Capped at 20. |
| `get_session`            | `GET /sessions/:id`                        | Fetch one session by id.                                               |
| `search_questions`       | `GET /questions?q=`                        | Full-text, optionally scoped to a `clientId`. Capped at 20.            |
| `list_session_questions` | `GET /sessions/:id/questions`              | All questions already linked to a session, in display order.           |
| `check_new_questions`    | `POST /question-proposals/bulk/check`      | Up to 100 drafts: close questions, client-name hits and the proposed action per draft. Saves nothing. |
| `list_session_proposals` | `GET /sessions/:id/question-proposals`     | The session's proposals, newest first: pending, approved or rejected with the reason. |

### Write tools

| Tool                     | Equivalent REST call                        | Notes                                                                |
|---------------------------|-----------------------------------------------|------------------------------------------------------------------------|
| `link_existing_question`   | `POST /sessions/:id/questions`              | Links a question already in the bank — call `search_questions` first to avoid a duplicate. |
| `propose_questions`        | `POST /question-proposals/bulk` (every row `PROPOSE`) | Sends up to 100 new questions for review; per-question outcome. A reviewer approves them into the bank, and each is linked to the session then. |

Tool descriptions and the server instructions steer the agent to link an existing question when one matches, and otherwise to `check_new_questions` then `propose_questions`, keeping client details in notes.

---

## Users

### `GET /users` · `admin`

List users with optional filters.

**Query params**

| Param | Type | Description |
|---|---|---|
| `role` | string | Users holding this role, among others (`ADMIN`, `MARKETER`, `SUPPORTER`, `CANDIDATE`, `REVIEWER`) |
| `isActive` | boolean | Default `true` |
| `page` | int | Default `0` |
| `limit` | int | Default `20` |

**Response `200`**
```json
{
  "data": [
    {
      "id": "uuid",
      "name": "string",
      "email": "string",
      "roles": ["SUPPORTER", "REVIEWER"],
      "isActive": true,
      "createdAt": "2024-01-15T10:00:00Z"
    }
  ],
  "total": 42,
  "page": 0,
  "limit": 20
}
```

---

### `POST /users` · `admin`

Create a new user.

**Request**
```json
{
  "name": "Jane Smith",
  "email": "jane@example.com",
  "password": "string (min 12 chars)",
  "roles": ["SUPPORTER", "REVIEWER"]
}
```

`roles` takes any of `CANDIDATE`, `MARKETER`, `SUPPORTER`, `ADMIN`, `REVIEWER`: at least one, and `CANDIDATE` only on its own (`400` otherwise). `REVIEWER` approves proposed questions; it can read questions and clients.

**Response `201`** — returns created user object.

---

### `GET /users/:id` · `admin` `self`

Get user by ID. Non-admin users may only fetch their own profile.

**Response `200`** — returns user object.

---

### `PATCH /users/:id` · `admin`

Update user fields.

**Request** (all fields optional)
```json
{
  "name": "string",
  "email": "string",
  "roles": ["SUPPORTER"],
  "isActive": false
}
```

`roles` replaces the user's roles, with the same rules as `POST /users`; omit it to keep them.

**Response `200`** — returns updated user object.

---

### `GET /users/lookup` · `admin` `marketer` `supporter` `ai_agent`

Case-insensitive partial name search, e.g. resolving "the candidate named Sarah" to an id from an AI agent chat. Returns a minimal `id`/`name`/`role` projection — deliberately excludes email, active status, and every other field to keep this agent-facing surface low-exposure. Unlike `GET /users`, this is not admin-only.

**Query params**

| Param   | Type   | Description                                              |
|---------|--------|------------------------------------------------------------|
| `query` | string | Required. Partial, case-insensitive match on name.          |
| `role`  | string | Optional filter, matching users who hold it among others (`ADMIN`, `MARKETER`, `SUPPORTER`, `CANDIDATE`, `REVIEWER`). Omit to search all roles. |

Results are capped at 20, sorted by name — not paginated.

**Response `200`**
```json
[
  { "id": "uuid", "name": "Sarah Connor", "role": "CANDIDATE" }
]
```

---

## Candidates

Minimal, name-only candidate lookups for display purposes (e.g. rendering a candidate's name on a process/session card). Deliberately separate from `GET /users/:id`, which is admin/self-only — marketer and supporter need candidate names but must not gain general user-lookup access.

### `GET /candidates` · `admin` `marketer` `supporter`

List candidates, paginated.

**Query params:** `ids` (optional, repeatable — filter to a specific set of candidate ids for batch name resolution), `page` (default `0`), `limit` (default `20`)

**Response `200`**
```json
{
  "data": [
    { "id": "uuid", "name": "string" }
  ],
  "total": 15,
  "page": 0,
  "limit": 20
}
```

---

### `GET /candidates/:id` · `admin` `marketer` `supporter`

Get a candidate by ID.

**Response `200`**
```json
{ "id": "uuid", "name": "string" }
```

Returns `404` if the id does not exist or does not belong to a user with the `CANDIDATE` role.

---

### `GET`, `PUT`, `DELETE /candidates/:id/edupulse-account` · `admin` `marketer`

The candidate's EduPulse account. The candidate finds their account ID in EduPulse and gives it to their marketer.

```json
{ "accountId": "github|12345" }
```

`PUT` links it, replacing an earlier link; `GET` returns it, `null` when there is none; `DELETE` unlinks it (`204`). `400` for a malformed ID or when EduPulse sign-in is not set up, `404` for an unknown candidate, `409` when another candidate has the account.

---

### `GET /edupulse/prep` · EduPulse candidate token only

What the linked candidate should prepare: the prep (see `GET /sessions/:id/prep`) of each of their `SCHEDULED` and `RESCHEDULED` sessions, the soonest first, each question once.

```json
{ "questionIds": ["uuid", "uuid"] }
```

Nothing else is returned, on purpose: EduPulse must not receive client information. `404` when the account is not linked to an active candidate. See [security.md](security.md#edupulse-prep).

---

## End clients

### `GET /clients` · `admin` `marketer` `supporter` `ai_agent`

List end clients.

**Query params:**

| Param            | Notes                                                                                                                     |
|------------------|---------------------------------------------------------------------------------------------------------------------------|
| `isActive`       | Boolean, default `true`.                                                                                                  |
| `page` / `limit` | Default `0` / `20`.                                                                                                       |
| `search`         | Free text, matched (case-insensitive, substring) against name and industry.                                               |
| `sort`           | `field,asc\|desc`, repeatable. Sortable fields: `name`, `industry`, `active`, `createdAt`. Any other field returns `400`. |

**Response `200`**
```json
{
  "data": [
    { "id": "uuid", "name": "string", "industry": "string", "nameMatchMode": "BLOCK", "isActive": true }
  ],
  "total": 10,
  "page": 0,
  "limit": 20
}
```

---

### `POST /clients` · `admin` `marketer`

**Request**
```json
{ "name": "Acme Corp", "industry": "Financial Services", "nameMatchMode": "BLOCK" }
```

`nameMatchMode` is optional (`BLOCK` when omitted) and only admins may send it; see [Question proposals](#question-proposals).

**Response `201`** — returns created client object.

---

### `PATCH /clients/:id` · `admin` `marketer`

**Request** (all fields optional)
```json
{ "name": "string", "industry": "string", "isActive": false, "nameMatchMode": "WARN" }
```

Changing `nameMatchMode` is admin-only (`403` for a marketer); sending the current value is not a change.

**Response `200`** — returns updated client object.

---

## Question bank

Questions live in the shared question bank service; IMS keeps none of its own (its `questions` and `question_versions` tables were dropped in Flyway `V5`). These endpoints keep IMS's shape and map it onto the bank:

- `topic` is the bank's tags: split on commas when written, joined with `", "` when read.
- `clientId` and `round` come from the sessions a question is linked to. They are filled only when the list is filtered by `clientId`, and a question appears under a client only once one of its sessions links it. A create checks `clientId` but stores neither field.
- `updatedBy` and `updatedAt` are null; the bank keeps them in its audit.
- The bank checks the caller's role again with the caller's own token. If it is down, these endpoints answer `503 QUESTION_BANK_UNAVAILABLE`.

### `GET /questions` · `admin` `marketer` `supporter` `ai_agent`

List active questions with optional filters.

**Query params**

| Param      | Type   | Description                                                          |
|------------|--------|-----------------------------------------------------------------------|
| `q`        | string | Full-text search, ranked by the bank. When present, `topic` is ignored; `clientId` still applies (looking through at most 1,000 bank results). |
| `clientId` | uuid   | Questions asked in this client's sessions                              |
| `topic`    | string | Questions having all of these tags (comma-separated, case ignored). Ignored when `q` is present. |
| `page`     | int    | Default `0`                                                            |
| `limit`    | int    | Default `20`                                                           |

**Response `200`**
```json
{
  "data": [
    {
      "id": "uuid",
      "clientId": "uuid",
      "topic": "Spring Boot",
      "round": "Technical Screen",
      "body": "Explain the difference between @Component and @Bean.",
      "version": 2,
      "active": true,
      "createdBy": "uuid",
      "updatedBy": "uuid",
      "createdAt": "2024-01-10T09:00:00Z",
      "updatedAt": "2024-01-20T11:00:00Z"
    }
  ],
  "total": 80,
  "page": 0,
  "limit": 20
}
```

---

### `POST /questions` · `admin`

Create a question in the bank, as the caller (the bank's `createdBy`). `version` starts at `1`. `clientId` must exist but is not stored, nor is `round` (see above); link the question to a session to place it. Supporters and AI agents add questions through [question proposals](#question-proposals).

**Request**
```json
{
  "clientId": "uuid",
  "topic": "string",
  "round": "string",
  "body": "string"
}
```

**Response `201`** — returns created question object.

---

### `GET /questions/:id` · `admin` `marketer` `supporter` `ai_agent`

Get a single question including version history metadata.

**Response `200`** — returns full question object.

---

### `PATCH /questions/:id` · `admin`

Update question content. A changed `body` adds a version in the bank (earlier versions are kept there); `topic` replaces the tags; `round` is ignored.

**Request** (all fields optional)
```json
{
  "topic": "string",
  "round": "string",
  "body": "string"
}
```

**Response `200`** — returns updated question object.

---

### `DELETE /questions/:id` · `admin`

Soft-delete a question. Sets `active = false`. The question remains in the database and linked to existing sessions.

**Response `204`** No content.

---

### `GET /questions/export` · `admin` `marketer` `supporter` `ai_agent`

Export the active question bank as a Markdown file, grouped by client (`##`) then topic (`###`).

**Query params**

| Param      | Type   | Description                                  |
|------------|--------|-----------------------------------------------|
| `clientId` | uuid   | Optional. Scope the export to one end client. |

**Response `200`** — `Content-Type: text/markdown; charset=UTF-8`, `Content-Disposition: attachment; filename="questions-by-client-<date>.md"`
```markdown
# Question Bank Export

## Acme Corp

### Spring Boot

- **[Technical Screen]** Explain the difference between @Component and @Bean.
```

---

### `GET /questions/export/by-topic` · `admin` `marketer` `supporter` `ai_agent`

Same export as above, with the grouping inverted: topic (`##`) then client (`###`).

**Query params**

| Param      | Type   | Description                                  |
|------------|--------|-----------------------------------------------|
| `clientId` | uuid   | Optional. Scope the export to one end client. |

**Response `200`** — `Content-Type: text/markdown; charset=UTF-8`, `Content-Disposition: attachment; filename="questions-by-topic-<date>.md"`
```markdown
# Question Bank Export

## Spring Boot

### Acme Corp

- **[Technical Screen]** Explain the difference between @Component and @Bean.
```

---

## Interview processes

### `GET /processes` · `admin` `marketer` `supporter` `candidate`

List interview processes.

**Query params:**

| Param      | Notes                                                                                                                                                                                    |
|------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `page`     | Default `0`.                                                                                                                                                                             |
| `limit`    | Default `20`.                                                                                                                                                                            |
| `search`   | Free text, matched (case-insensitive, substring) against candidate name, client name, technology, and job id.                                                                            |
| `status`   | Exact match: `ACTIVE`, `COMPLETED`, `WITHDRAWN`, `CANCELLED`.                                                                                                                            |
| `clientId` | Exact match on `clientId`.                                                                                                                                                               |
| `startedFrom` / `startedTo` | `yyyy-MM-dd` (plain date, no time/zone). Filters on `startedAt`, inclusive on both ends - `startedTo` covers the entire day (interpreted as UTC day boundaries). `400` if `startedFrom` is after `startedTo`. |
| `hasPendingSession` | `true` / `false`. Whether the process has any session that is `SCHEDULED`, `IN_REVIEW`, or `RESCHEDULED`. `status=ACTIVE&hasPendingSession=false` finds stalled processes — active but nothing moving them forward. |
| `sort`     | `field,asc\|desc`, repeatable. Sortable fields: `candidateName`, `clientName`, `technology`, `status`, `startedAt`, `closedAt`, `createdAt`, `updatedAt`. Any other field returns `400`. |

**Role constraints:**
- Candidate: own processes only (filtered automatically by JWT identity) — `search`/`status`/`clientId`/date-range further narrow within that set
- Admin / marketer / supporter: all processes

**Response `200`**
```json
{
  "data": [
    {
      "id": "uuid",
      "candidateId": "uuid",
      "clientId": "uuid",
      "marketerId": "uuid",
      "technology": "Java Full Stack",
      "jobId": "9548BR",
      "description": "string",
      "status": "ACTIVE",
      "startedAt": "2024-01-01T00:00:00Z",
      "closedAt": null,
      "createdAt": "2024-01-01T00:00:00Z",
      "updatedAt": "2024-01-15T12:00:00Z",
      "sessions": null,
      "currentRound": "2nd round",
      "sessionCount": 2,
      "lastSessionAt": "2024-01-15T14:00:00Z",
      "lastSessionStatus": "PASSED"
    }
  ],
  "total": 15,
  "page": 0,
  "limit": 20
}
```

`sessions` is always `null` here — it's only populated by `GET /processes/:id` (see below), to avoid an extra query per row. `currentRound`, `lastSessionAt`, and `lastSessionStatus` describe the latest session by `scheduledAt` (all `null` when there are none).

`status` values: `ACTIVE`, `COMPLETED`, `WITHDRAWN`, `CANCELLED`

`jobId` is the requisition/job code, when known (e.g. `9548BR` extracted from a technology string like "Java Developer (9548BR)"). Nullable — not every process has one. Two processes for the same candidate + client are treated as the same engagement when their `jobId` matches; see [Schedule import](#schedule-import).

---

### `POST /processes` · `admin` `marketer`

Open a new interview process for a candidate.

**Request**
```json
{
  "candidateId": "uuid",
  "clientId": "uuid",
  "marketerId": "uuid",
  "technology": "string",
  "jobId": "string (optional)",
  "description": "string (optional)"
}
```

`status` defaults to `ACTIVE`. `startedAt` set server-side — initially the creation time, then kept in sync with the earliest session's `scheduledAt` once a session is created for the process (via `POST /processes/:id/sessions` or CSV import; see [Schedule import](#schedule-import)).

**Response `201`** — returns created process object.

---

### `GET /processes/:id` · `admin` `marketer` `supporter` `candidate`

Get process by ID.

**Role constraints:**
- Candidate: own process only
- Admin / marketer / supporter: any process

**Response `200`** — same shape as a list item, plus a populated `sessions` array (the process's sessions, ordered by `scheduledAt`; `[]` if none). `sessions` is `null` on list responses (`GET /processes`) to avoid an extra query per row.

---

### `PATCH /processes/:id` · `admin` `marketer`

Update process-level fields or close the process.

**Request** (all fields optional)
```json
{
  "technology": "string",
  "jobId": "string",
  "description": "string",
  "status": "COMPLETED | WITHDRAWN | CANCELLED",
  "closedAt": "2024-03-01T00:00:00Z"
}
```

**Response `200`** — returns updated process object.

---

### `GET /processes/:id/timeline` · `admin` `marketer`

Full progression view: all rounds with outcomes, question counts, and feedback status.

**Response `200`**
```json
{
  "processId": "uuid",
  "technology": "string",
  "rounds": [
    {
      "sessionId": "uuid",
      "round": "1st round",
      "scheduledAt": "2024-02-01T14:00:00Z",
      "status": "PASSED",
      "supporterId": "uuid",
      "questionsCount": 8,
      "feedbackSubmitted": true,
      "statusChangedAt": "2024-02-01T15:30:00Z",
      "statusChangedBy": "uuid"
    }
  ]
}
```

---

### `GET /processes/:id/feedback` · `admin` `marketer`

All submitted feedback across all rounds in a process, ordered by `scheduledAt` ascending.

**Response `200`**
```json
{
  "processId": "uuid",
  "feedback": [
    {
      "sessionId": "uuid",
      "round": "1st round",
      "scheduledAt": "2024-02-01T14:00:00Z",
      "supporterId": "uuid",
      "body": "string",
      "submittedAt": "2024-02-01T15:45:00Z"
    }
  ]
}
```

---

### `GET /processes/technologies/lookup` · `admin` `marketer` `supporter` `ai_agent`

Autocomplete over the distinct technologies already in use — `technology` is free text, so this surfaces existing spellings instead of a fixed enum. Case/whitespace variants collapse into one entry. Backed by a Redis-cached catalog (30 min TTL, evicted on create/update and schedule import).

**Query params**

| Param   | Type   | Description                                                               |
|---------|--------|-----------------------------------------------------------------------------|
| `query` | string | Optional. Partial, case-insensitive match. Omit/blank for the most-used values. |

Prefix matches rank ahead of mid-string matches, then most-used first. Capped at 20 — not paginated.

**Response `200`**
```json
["Java", "JavaScript", "React"]
```

---

## Interview sessions

### `GET /sessions` · `admin` `marketer` `supporter` `ai_agent`

List sessions across all processes, paginated.

**Query params:**

| Param                                  | Notes                                                                                                                                                                                    |
|----------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| `status` / `processId` / `supporterId` | Optional exact-match filters.                                                                                                                                                            |
| `clientId`                             | Exact match on the client of the session's process.                                                                                                                                     |
| `round`                                | Free text, matched (case-insensitive, substring) against `round` only. Narrower than `search` below.                                                                                    |
| `page` / `limit`                       | Default `0` / `20`.                                                                                                                                                                      |
| `search`                               | Free text, matched (case-insensitive, substring) against candidate name, round, mode, and description.                                                                                   |
| `scheduledFrom` / `scheduledTo`        | `yyyy-MM-dd` (plain date, no time/zone). Filters on `scheduledAt`, inclusive on both ends - `scheduledTo` covers the entire day (interpreted as UTC day boundaries). `400` if `scheduledFrom` is after `scheduledTo`. |
| `sort`                                 | `field,asc\|desc`, repeatable. Sortable fields: `candidateName`, `clientName`, `round`, `mode`, `durationMinutes`, `status`, `scheduledAt`, `statusChangedAt`, `createdAt`, `updatedAt`. Any other field returns `400`. |

**Response `200`** — `candidateName`, `clientName`, `clientId`, and `technology` are joined from the session's process; `supporterName` from the assigned supporter.
```json
{
  "data": [
    {
      "id": "uuid",
      "processId": "uuid",
      "supporterId": "uuid",
      "round": "1st round",
      "mode": "Microsoft Teams",
      "durationMinutes": 60,
      "description": "string",
      "status": "SCHEDULED",
      "scheduledAt": "2024-02-15T14:00:00Z",
      "statusChangedAt": null,
      "statusChangedBy": null,
      "createdAt": "2024-01-20T09:00:00Z",
      "updatedAt": "2024-01-20T09:00:00Z",
      "candidateName": "string",
      "clientName": "string",
      "clientId": "uuid",
      "technology": "string",
      "supporterName": "string"
    }
  ],
  "total": 42,
  "page": 0,
  "limit": 20
}
```

---

### `GET /processes/:id/sessions` · `admin` `marketer` `supporter` `candidate`

List sessions within a process.

**Role constraints:**
- Candidate: own process only; denied 403 if the process does not belong to them
- Admin / marketer / supporter: all sessions in the process, regardless of assignment

**Response `200`** — array of session objects, ordered by `scheduledAt`.

```json
[
  {
    "id": "uuid",
    "processId": "uuid",
    "supporterId": "uuid",
    "round": "1st round",
    "mode": "Microsoft Teams",
    "durationMinutes": 60,
    "description": "string",
    "status": "SCHEDULED",
    "scheduledAt": "2024-02-15T14:00:00Z",
    "statusChangedAt": null,
    "statusChangedBy": null,
    "createdAt": "2024-01-20T09:00:00Z",
    "updatedAt": "2024-01-20T09:00:00Z"
  }
]
```

---

### `POST /processes/:id/sessions` · `admin` `marketer`

Schedule a new round within a process.

**Request**
```json
{
  "supporterId": "uuid",
  "round": "1st round",
  "mode": "Microsoft Teams",
  "durationMinutes": 60,
  "scheduledAt": "2024-02-15T14:00:00Z",
  "description": "string (optional)"
}
```

`status` defaults to `SCHEDULED`.

**Response `201`** — returns created session object.

---

### `GET /sessions/:id` · `admin` `marketer` `supporter` `candidate` `ai_agent`

Get session by ID.

**Role constraints:**
- Candidate: sessions belonging to their own process only
- Admin / marketer / supporter / AI agent: any session, regardless of assignment — agent reads are intentionally not scoped to the issuing supporter

**Response `200`** — returns session object.

---

### `PATCH /sessions/:id` · `admin` `marketer`

Update session logistics fields.

**Request** (all fields optional)
```json
{
  "supporterId": "uuid",
  "round": "string",
  "mode": "string",
  "durationMinutes": 90,
  "scheduledAt": "2024-02-20T10:00:00Z",
  "description": "string"
}
```

**Response `200`** — returns updated session object.

---

### `PATCH /sessions/:id/status` · `admin` `marketer` `supporter`

Transition session status. Role constraints are enforced server-side.

**Request**
```json
{ "targetStatus": "IN_REVIEW" }
```

`targetStatus` values: `IN_REVIEW`, `PASSED`, `REJECTED`, `NO_SHOW`, `CANCELLED`

**Permitted transitions by role**

| From        | To          | Roles                   |
|-------------|-------------|-------------------------|
| `SCHEDULED` | `IN_REVIEW` | `supporter`             |
| `SCHEDULED` | `CANCELLED` | `marketer`, `admin`     |
| `IN_REVIEW` | `PASSED`    | `supporter`, `marketer` |
| `IN_REVIEW` | `REJECTED`  | `supporter`, `marketer` |
| `IN_REVIEW` | `NO_SHOW`   | `supporter`, `marketer` |
| `IN_REVIEW` | `CANCELLED` | `marketer`, `admin`     |

Returns `409` if the transition is not permitted from the current status.
Returns `403` if the caller's role is not permitted for the requested transition.

Writes to `status_history`. Sets `statusChangedBy` from JWT and `statusChangedAt` to `now()`.

**Response `200`** — returns the updated session object.

---

### `GET /sessions/:id/status-history` · `admin` `marketer`

Full audit trail of all status transitions for a session.

**Response `200`**
```json
{
  "sessionId": "uuid",
  "history": [
    {
      "fromStatus": null,
      "toStatus": "SCHEDULED",
      "changedBy": "uuid",
      "changeSource": "MANUAL",
      "changedAt": "2024-01-20T09:00:00Z"
    },
    {
      "fromStatus": "SCHEDULED",
      "toStatus": "IN_REVIEW",
      "changedBy": null,
      "changeSource": "BACKGROUND_JOB",
      "changedAt": "2024-02-15T15:00:00Z"
    }
  ]
}
```

`changeSource` values: `MANUAL`, `BACKGROUND_JOB`

---

### `GET /sessions/modes/lookup` · `admin` `marketer` `supporter` `ai_agent`

Autocomplete over the distinct session modes already in use — `mode` is free text, so this surfaces existing spellings instead of a fixed enum. Case/whitespace variants collapse into one entry. Backed by a Redis-cached catalog (30 min TTL, evicted on create/update and schedule import).

**Query params**

| Param   | Type   | Description                                                               |
|---------|--------|-----------------------------------------------------------------------------|
| `query` | string | Optional. Partial, case-insensitive match. Omit/blank for the most-used values. |

Prefix matches rank ahead of mid-string matches, then most-used first. Capped at 20 — not paginated.

**Response `200`**
```json
["Video call", "Phone", "In person"]
```

---

### `GET /sessions/rounds/lookup` · `admin` `marketer` `supporter` `ai_agent`

Autocomplete over the distinct session rounds already in use — `round` is free text, so this surfaces existing spellings instead of a fixed enum. Case/whitespace variants collapse into one entry. Backed by a Redis-cached catalog (30 min TTL, evicted on create/update and schedule import).

**Query params**

| Param   | Type   | Description                                                               |
|---------|--------|-----------------------------------------------------------------------------|
| `query` | string | Optional. Partial, case-insensitive match. Omit/blank for the most-used values. |

Prefix matches rank ahead of mid-string matches, then most-used first. Capped at 20 — not paginated.

**Response `200`**
```json
["Round 1", "Technical", "Final"]
```

---

## Session questions

### `GET /sessions/:id/questions` · `admin` `marketer` `supporter` `reviewer` `candidate` `ai_agent`

Get questions linked to a session, ordered by `displayOrder`. `topic` and `body` are joined from the linked question so the list renders without a per-question lookup.

**Role constraint:** a candidate reads only the sessions of their own processes (`403` otherwise), and gets `notes` as `null`: notes are the supporters' annotations. Staff read any session, notes included; a supporter need not be assigned to it.

If the question bank is down, the session's cached list is served when present; otherwise `503` `QUESTION_BANK_UNAVAILABLE`.

**Response `200`** — array of session-question objects.

```json
[
  {
    "id": "uuid",
    "sessionId": "uuid",
    "questionId": "uuid",
    "displayOrder": 1,
    "notes": "string",
    "createdAt": "2024-01-20T09:00:00Z",
    "topic": "string",
    "body": "string"
  }
]
```

---

### `GET /sessions/:id/prep` · `admin` `marketer` `supporter` `reviewer` `candidate` `ai_agent`

Prep for an interview: the questions asked in every session with the same client and round as this one, this session included, each question once. Rounds match ignoring case and repeated spaces, so `2nd round` and `2nd  Round` are one round. Questions are ordered by the lowest `displayOrder` they were asked at, then by the earliest session. Questions the bank no longer has are left out.

**Role constraint:** as for `GET /sessions/:id/questions`: a candidate reads only their own sessions, and gets `notes` as `null`; prep shows them questions from other candidates' sessions with the client, never those sessions' notes.

**Response `200`**

```json
{
  "sessionId": "uuid",
  "clientId": "uuid",
  "round": "2nd round",
  "sessions": 2,
  "questions": [
    {
      "questionId": "uuid",
      "topic": "spring",
      "body": "string",
      "displayOrder": 1,
      "timesAsked": 2,
      "notes": ["string"]
    }
  ]
}
```

`sessions` counts the matched sessions; `timesAsked` is in how many of them the question was linked; `notes` holds the non-blank notes from those links (`null` for a candidate).

Each session's list comes from the same per-session cache as `GET /sessions/:id/questions`, so with the bank down prep still answers when every matched session is cached, and returns `503` `QUESTION_BANK_UNAVAILABLE` otherwise, never a partial or empty list.

---

### `POST /sessions/:id/questions` · `admin` `supporter` `ai_agent`

Link a question from the bank to this session.

**Role constraint:** Supporter must be the assigned supporter for this session. AI agent writes are **not** scoped to an assignment — an agent key can link a question to any session.

**Request**
```json
{
  "questionId": "uuid",
  "displayOrder": 1,
  "notes": "string (optional)"
}
```

Returns `409` if the question is already linked to this session.
Returns `404` if the question is inactive or does not exist.

**Response `201`** — returns session-question object.

---

### `PUT /sessions/:id/questions/order` · `admin` `supporter`

Save the order of a session's questions. `displayOrder` is renumbered from `1` in the order given; linked questions left out of the request follow in their current order.

**Role constraint:** Supporter must be the assigned supporter for this session.

**Request**
```json
{ "questionIds": ["uuid", "uuid"] }
```

Returns `400` if the list is empty or repeats a question.
Returns `404` if a question is not linked to this session.

**Response `204`** No content.

---

### `DELETE /sessions/:id/questions/:question_id` · `admin` `supporter`

Unlink a question from a session. The question remains in the bank.

**Role constraint:** Supporter must be the assigned supporter for this session.

**Response `204`** No content.

---

## Question proposals

New questions enter the question bank through proposals. A supporter (or an admin, or an AI agent) drafts a question for a session; IMS shows close existing questions, so one can be linked instead, and checks the draft for client names. Otherwise the draft waits as `PENDING` until a reviewer approves it, which creates the question in the bank under the reviewer's identity and links it to the session, or rejects it with a reason. The bank holds no approval state.

**Client-name check.** The draft's text and topics are compared with every client's name: whole words, case ignored, any whitespace between a name's words. Notes are not checked; client details belong there. A client's `nameMatchMode` decides what a hit does: `BLOCK` (default) refuses the draft with `422`; `WARN`, for names that are also common words or technologies (Oracle, Target), lets it through and shows it to the reviewer. Admins set the mode (`PATCH /clients/:id`).

**Close questions.** Up to 5 active questions sharing words with the draft, best first. `sameText` marks one whose body equals the draft after trimming, collapsing whitespace and ignoring case.

**Proposal object**
```json
{
  "id": "uuid",
  "sessionId": "uuid",
  "clientId": "uuid",
  "clientName": "Acme Corp",
  "round": "Round 1",
  "body": "Explain the Java memory model.",
  "tags": ["java", "concurrency"],
  "notes": "string | null",
  "displayOrder": 3,
  "status": "PENDING | APPROVED | REJECTED",
  "matches": [{ "id": "uuid", "body": "string | null", "topic": "string | null", "sameText": false }],
  "clientNameWarnings": [{ "clientId": "uuid", "clientName": "Oracle", "mode": "WARN", "field": "BODY | TAG" }],
  "proposedBy": { "id": "uuid", "name": "string" },
  "reviewedBy": { "id": "uuid", "name": "string" },
  "reviewedAt": "ISO 8601 | null",
  "rejectionReason": "string | null",
  "createdQuestionId": "uuid | null",
  "createdAt": "ISO 8601"
}
```

`matches[].body` is null when the question is no longer available, or when the bank is down while proposals are listed.

**`422` client name**
```json
{
  "status": 422,
  "detail": "The question names a client (Acme Corp). Move client details into the notes.",
  "code": "CLIENT_NAME_IN_QUESTION",
  "hits": [{ "clientId": "uuid", "clientName": "Acme Corp", "mode": "BLOCK", "field": "BODY" }]
}
```

---

### `POST /question-proposals/check` · `admin` `supporter` `ai_agent`

What submitting the draft would find. Saves nothing.

**Role constraint:** as for `POST /sessions/:id/questions`: a supporter must be assigned to the session.

**Request**
```json
{ "sessionId": "uuid", "body": "string", "tags": ["string"] }
```

**Response `200`**
```json
{
  "matches": [{ "id": "uuid", "body": "string", "topic": "string", "sameText": false }],
  "clientNameHits": [{ "clientId": "uuid", "clientName": "string", "mode": "BLOCK", "field": "BODY" }],
  "blocked": true
}
```

`blocked` is true when any hit is `BLOCK`.

---

### `POST /question-proposals` · `admin` `supporter` `ai_agent`

Submit a draft for review. Same role constraint as the check.

**Request**
```json
{
  "sessionId": "uuid",
  "body": "string",
  "tags": ["string"],
  "notes": "string (optional)",
  "displayOrder": 1
}
```

`tags` are trimmed, de-duplicated ignoring case, and split on commas; when none are given, the session's technology is used. `notes` and `displayOrder` are used for the session link on approval.

**Response `201`** — the new proposal. **`200`** — the proposal already pending for the same draft in this session (trimmed, whitespace collapsed, case ignored). **`422`** `CLIENT_NAME_IN_QUESTION` — the draft names a `BLOCK` client.

---

### `POST /question-proposals/bulk/check` · `admin` `supporter` `ai_agent`

The bulk upload's review list: each row's close questions, client-name hits and proposed action. Saves nothing; the uploader then applies their choices with `POST /question-proposals/bulk`. Same role constraint as the check.

**Request** (1 to 100 rows; a blank row is reported, not refused)
```json
{
  "sessionId": "uuid",
  "rows": [{ "body": "string", "tags": ["string"], "notes": "string (optional)" }]
}
```

**Response `200`**
```json
{
  "rows": [
    {
      "index": 0,
      "body": "string",
      "tags": ["string"],
      "notes": "string | null",
      "action": "PROPOSE",
      "questionId": "uuid | null",
      "pendingProposalId": "uuid | null",
      "duplicateOfRow": "number | null",
      "matches": [{ "id": "uuid", "body": "string", "topic": "string", "sameText": false }],
      "clientNameHits": [{ "clientId": "uuid", "clientName": "string", "mode": "WARN", "field": "BODY" }],
      "error": "string | null"
    }
  ],
  "counts": { "PROPOSE": 94, "LINK": 1, "ALREADY_LINKED": 1, "ALREADY_PENDING": 1, "DUPLICATE": 1, "BLOCKED": 1, "INVALID": 1 }
}
```

| `action` | Meaning |
|---|---|
| `PROPOSE` | Nothing with the same text: send it for review |
| `LINK` | A question with the same text exists (`questionId`): link it. Wins over a client-name hit, since linking adds no text |
| `ALREADY_LINKED` | The same-text question is already linked to the session |
| `ALREADY_PENDING` | The same draft already waits for review in the session (`pendingProposalId`) |
| `DUPLICATE` | An earlier row has the same text (`duplicateOfRow`, from 0); not searched |
| `BLOCKED` | Names a `BLOCK` client; move the detail into the notes |
| `INVALID` | No question text (`error`) |

`tags` are what a proposal would carry (the session's technology when none were given). **`400`** — no rows or more than 100.

---

### `POST /question-proposals/bulk` · `admin` `supporter` `ai_agent`

Applies the uploader's choice for each row. Each row is its own transaction: one failure does not undo the others. Proposals made here wait for a reviewer like any other; nothing reaches the bank until approval.

**Request** (1 to 100 rows)
```json
{
  "sessionId": "uuid",
  "rows": [
    { "choice": "PROPOSE", "body": "string", "tags": ["string"], "notes": "string", "displayOrder": 3 },
    { "choice": "LINK", "questionId": "uuid", "notes": "string", "displayOrder": 4 },
    { "choice": "SKIP" }
  ]
}
```

**Response `200`**
```json
{
  "total": 3, "proposed": 1, "linked": 1, "skipped": 1, "failed": 0,
  "results": [
    { "index": 0, "outcome": "PROPOSED", "proposalId": "uuid", "questionId": null, "error": null, "code": null }
  ]
}
```

`outcome` is `PROPOSED`, `ALREADY_PENDING` (counted in `proposed`), `LINKED`, `SKIPPED` or `FAILED`, with `error` and, for a client name, `code` `CLIENT_NAME_IN_QUESTION`. The checks run again, so a row that changed since the review list is still refused.

---

### `GET /question-proposals` · `admin` `reviewer`

**Query params:** `status` (`PENDING`, `APPROVED`, `REJECTED`; all when omitted), `page` / `limit`, `sort` (default `createdAt,asc`).

**Response `200`** — pagination envelope of proposal objects.

---

### `GET /sessions/:id/question-proposals` · `admin` `reviewer` `supporter` `ai_agent`

Every proposal for the session, newest first. A supporter must be assigned to the session.

**Response `200`** — array of proposal objects.

---

### `GET /question-proposals/:id` · `admin` `reviewer` `proposer`

**Response `200`** — proposal object. `403` for anyone else.

---

### `POST /question-proposals/:id/approve` · `admin` `reviewer`

Creates the question in the bank as the caller (the bank's `createdBy` and audit name the reviewer), links it to the proposal's session with its notes and display order, and marks the proposal `APPROVED`.

**Request** (optional; each field replaces the draft's)
```json
{ "body": "string", "tags": ["string"] }
```

Edits are checked for client names again (`422`). If the bank refuses or is down, nothing changes and the proposal stays `PENDING`.

**Response `200`** — the approved proposal, with `createdQuestionId`. **`409`** — already approved or rejected.

---

### `POST /question-proposals/:id/reject` · `admin` `reviewer`

**Request**
```json
{ "reason": "string" }
```

Nothing is created; the reason is kept and shown to the proposer.

**Response `200`** — the rejected proposal. **`400`** — blank reason. **`409`** — already reviewed.

---

## Feedback

### `GET /sessions/:id/feedback` · `admin` `marketer` `supporter`

Get feedback for a session.

- Any supporter, marketer, or admin may read the feedback for any session (view-all), regardless of who authored it.
- Only writes (`POST`/`PATCH`) are scoped to the assigned supporter — see below.

Returns `404` if no feedback record exists yet.

---

### `POST /sessions/:id/feedback` · `supporter`

Create a feedback draft. Only the session's assigned supporter may create it — returns `403` otherwise.

**Request**
```json
{ "body": "string" }
```

`supporterId` set from JWT. `isSubmitted` defaults to `false`.

Returns `409` if a feedback record already exists — use `PATCH` to update.

**Response `201`** — returns feedback object.

---

### `PATCH /sessions/:id/feedback` · `supporter`

Update or submit feedback. Only the authoring supporter may update it — returns `403` otherwise, including for admin and marketer.

**Request** (all fields optional)
```json
{
  "body": "string",
  "isSubmitted": true
}
```

Once `isSubmitted = true`, `body` becomes read-only and any further `PATCH` returns `409`. `submittedAt` set server-side on submission.

**Response `200`** — returns updated feedback object.

---

## Schedule import

### `POST /imports/interview-schedule` · `admin` `marketer` `supporter`

Bulk-imports an interview schedule CSV, reconciling it against `users`, `end_clients`, `interview_processes`, and `interview_sessions` — creating or updating each as needed instead of hand-entering rows through the endpoints above.

**Request:** `multipart/form-data`, single part named `file` (a `.csv` file).

CSV columns (header row required, in any order):

| Column              | Maps to                                                                                       |
|---------------------|-----------------------------------------------------------------------------------------------|
| `Candidate Name`    | Candidate user, matched/created by name                                                       |
| `Lead Name`         | Marketer user, matched/created by name                                                        |
| `Technology`        | `interview_processes.technology`; trailing `(...)` parsed as `jobId` when it contains a digit |
| `Interview Date`    | e.g. `01-Jul-26` (`dd-MMM-yy`)                                                                |
| `Time`              | e.g. `1 PM EST`, `2:30 PM EST` — interpreted in `America/New_York`                            |
| `Duration`          | e.g. `1 Hour`, `45 Min` — must match this shape or the row fails                              |
| `Mode of interview` | `interview_sessions.mode` (free text)                                                         |
| `Client name`       | End client, matched/created by name                                                           |
| `Interview Round`   | `interview_sessions.round` (free text)                                                        |
| `Status`            | `Scheduled`/`Reschedule` → `SCHEDULED`; anything else defaults to `SCHEDULED` with a warning  |

**Matching rules:**
- Candidate/marketer name matching is case-insensitive (falls back to first-token match). No match → an inactive placeholder user is created (`<slug>.candidate@system.local` / `<slug>.marketer@system.local`, random password) for an admin to reconcile later.
- Rows are grouped into one `interview_process` by `(candidateId, clientId, jobId)` when a job id was parsed from `Technology`; otherwise by exact `(candidateId, clientId, technology)` text match. Round order is not validated — `jobId` (not round-name sequencing) is what ties multiple rows together, and chronological order simply follows each session's `scheduledAt`.
- Sessions are upserted by `(processId, round)`: a row matching an existing session updates `scheduledAt`/`durationMinutes`/`mode` in place (covers reschedules and re-importing the same sheet) rather than duplicating.
- Supporter assignment: if the caller has the `supporter` role, they're assigned to every session they import. Otherwise a supporter is auto-assigned per session — first excluding anyone with a conflicting time window, then picking the least-loaded remaining supporter. No supporter available → that row fails.
- After each row, the process's `startedAt` is recomputed as `MIN(scheduledAt)` across its sessions — so it reflects the earliest imported round regardless of row order in the sheet, not the moment the CSV happened to be uploaded.

**Response `200`**
```json
{
  "totalRows": 53,
  "imported": 48,
  "updated": 3,
  "failed": 2,
  "results": [
    {
      "rowNumber": 2,
      "outcome": "IMPORTED",
      "candidateId": "uuid",
      "processId": "uuid",
      "sessionId": "uuid",
      "warnings": [],
      "error": null
    },
    {
      "rowNumber": 53,
      "outcome": "FAILED",
      "candidateId": null,
      "processId": null,
      "sessionId": null,
      "warnings": [],
      "error": "Unrecognized duration format: Powerday"
    }
  ]
}
```

`outcome` values: `IMPORTED`, `UPDATED`, `FAILED`. A failed row does not fail the batch or roll back rows already processed — check `results` for per-row detail.

Returns `400` if no file is attached or the file isn't a `.csv`.

---

## Pagination envelope

All list endpoints that return paginated results use:

```json
{
  "data": [],
  "total": 100,
  "page": 0,
  "limit": 20
}
```

`page` is zero-based. Session list scoped to a process (`GET /processes/:id/sessions`) returns a plain array, not a paginated envelope; the top-level `GET /sessions` endpoint uses the paginated envelope like other list endpoints.

---

## Rate limiting

| Scope               | Limit                          |
|---------------------|--------------------------------|
| `POST /auth/login`  | 10 requests / minute per IP    |
| All other endpoints | 300 requests / minute per user |

Rate limit headers returned on every response:
```
X-RateLimit-Limit: 300
X-RateLimit-Remaining: 287
X-RateLimit-Reset: 1705312800
```

---

## Versioning

API is versioned via URL prefix (`/v1/`). Breaking changes increment the version. Non-breaking additions (new optional fields, new endpoints) are added without version increment.
