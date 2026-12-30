# Security

---

## Authentication

### JWT (JSON Web Tokens)

| Property | Value |
|---|---|
| Algorithm | `HS256` (HMAC-SHA256) |
| Access token TTL | 1 hour |
| Refresh token TTL | 7 days |
| Secret storage | AWS Secrets Manager (`jwt-secret`) |
| Secret rotation | Every 90 days via Lambda |

**Access token payload:**
```json
{
  "sub": "user@example.com",
  "uid": "user-uuid",
  "authorities": ["ROLE_SUPPORTER", "ROLE_REVIEWER"],
  "iat": 1705312800,
  "exp": 1705316400
}
```

**Token flow:**
1. `POST /auth/login` → returns `access_token` + `refresh_token`
2. Client stores `access_token` in memory (not localStorage), `refresh_token` in `HttpOnly` cookie
3. API calls include `Authorization: Bearer {access_token}`
4. On 401, client calls `POST /auth/refresh` using the cookie — transparently rotates tokens
5. `POST /auth/logout` → server adds `refresh_token` to Redis blocklist (TTL = remaining token lifetime)

### API key authentication

An alternative authentication path for MCP-capable AI clients (Claude Desktop, claude.ai, Perplexity) calling the API directly during a live interview, instead of a human operating the dashboard with a JWT. One issued key is presented over either of two transports, chosen by what the calling client supports:

| Property           | `X-API-Key` (REST/programmatic)                                                                               | `Authorization: Bearer` (MCP hosted connectors)                                                                                                                       |
|--------------------|---------------------------------------------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Format             | `aik_` + 43 base62 chars drawn from `SecureRandom` (~256 bits of entropy)                                     | A JWT wrapping the same key's id (`sub`), signed with the app's existing JWT secret                                                                                   |
| Validation         | SHA-256 hash lookup against the stored `key_hash`                                                             | Signature + claims parsing via `ApiKeyTokenProvider` (extends jwt-core's `SimpleTokenProvider`); the key row is still re-resolved on every call to enforce revocation |
| Why this transport | Deliberately not `Authorization`, so it can't collide with the JWT Bearer scheme, for direct/scripted callers | Clients whose connector settings take a plain bearer token. Claude and ChatGPT connectors sign in over OAuth instead: see [MCP over OAuth](#mcp-over-oauth)     |

Both resolve to the same `ApiKey` row, the same owning supporter, and the same granted authority. Only the raw key (`X-API-Key` use) is hashed and stored; the bearer JWT is never persisted — it's self-verifying and stateless, re-derivable only by revoking the key and issuing a new one.

| Property             | Value                                                                                                                                              |
|----------------------|----------------------------------------------------------------------------------------------------------------------------------------------------|
| Storage              | SHA-256 hash of the raw key + a 12-char plaintext prefix only — both credentials are shown once, at issuance, and never stored in recoverable form |
| Granted authority    | `ROLE_AI_AGENT` only — never the issuing supporter's own role                                                                                      |
| Default / max expiry | 90 days / 180 days — mirrored onto the bearer JWT's own `exp` claim at issuance                                                                    |
| Issuance             | `POST /api-keys`, self-service, by the owning supporter (or admin) — see [API reference](api-reference.md#api-keys)                                |

**Why a distinct authority, not the owner's role:** a key is issued by and tied to an owning supporter, but the intent is a narrow, audit-friendly grant for one workflow (question capture) — not "give this AI client everything the supporter can do." `ROLE_AI_AGENT` is attached only to API-key-authenticated requests and is never present on a human's JWT-derived `Authentication`.

**Chain wiring:** `ApiKeyAuthFilter` runs ahead of the JWT validator filter in the same `SecurityFilterChain`. `X-API-Key`, if present, is authoritative and validated strictly — invalid, revoked, or expired keys are rejected with `401` before reaching any controller, using the same `ProblemDetail` error shape as JWT failures. Otherwise, an `Authorization: Bearer` token is tried as an API-key JWT; if that fails (wrong signature, no matching row — i.e. it's not one of ours), the filter does *not* reject the request, it passes through untouched so `JwtTokenValidatorFilter` gets the next look, keeping human JWT logins on that same header unaffected.

**Rate limiting and audit:** not yet key-specific — API-key traffic currently falls under the standard per-user limit below, since it resolves to the owning supporter. A dedicated per-key Redis limit and `createdByApiKeyId` write attribution are planned but not yet implemented.

### MCP over OAuth

MCP clients that only connect over OAuth (Claude and ChatGPT connectors among them) sign in through IMS itself: IMS is an OAuth 2.1 authorization server (Spring Authorization Server, part of Spring Security 7.2; package `oauth`, Flyway `V6` and `V7`). Users sign in and approve clients in the web app (`IMS_WEB_URL`). API keys keep working next to it, for scripts and clients that take a plain token.

**How a client connects:**

1. It calls the MCP endpoint (`/mcp/sse`) and gets `401` with `WWW-Authenticate: Bearer resource_metadata=".../.well-known/oauth-protected-resource"`.
2. That metadata (RFC 9728) names the authorization server (`authorization_servers`, IMS's public URL `IMS_PUBLIC_URL`) and the one scope, `mcp`. The server's own metadata is at `/.well-known/oauth-authorization-server` (RFC 8414). It lists only what IMS allows: the `authorization_code` and `refresh_token` grants, the `mcp` scope, `client_secret_basic`, `client_secret_post` and `none` (public clients) at the token and revocation endpoints, and no mTLS or DPoP.
3. The client registers itself at `/oauth2/register` (RFC 7591, open: `OAUTH_OPEN_REGISTRATION`), or uses a client ID and secret a supporter created in Settings.
4. The user's browser goes to `/oauth2/authorize`. Not signed in there, it goes to the web app's `/oauth/continue?request=<id>`; the request ID is kept in the IMS session (`WebSignInEntryPoint`). The web app signs the user in if needed (`/login?next=...`), then, with the user's token, gets a handoff code for that request ID (`POST /oauth-handoffs`) and sends the browser to `/oauth2/handoff?code=...` on IMS's public URL, as the response's `handoffUrl` gives it (the web app's own `BACKEND_API_URL` may be another host for IMS, where the browser has no session). That signs the IMS session in and resumes the authorize request (`HandoffAuthenticationFilter`). A user already signed in to the web app types no password.
5. IMS redirects to the web app's consent page, `/oauth/consent?client_id&scope&state` (once per client). Its Allow and Deny forms post straight back to `/oauth2/authorize`; Deny sends the client `access_denied`.
6. The client exchanges the code at `/oauth2/token`, with PKCE, for an access token (1 hour) and a refresh token (30 days, rotated on every use).

| Property            | Value                                                                                                                                                                                                                        |
|---------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Who may authorize   | Admins and supporters, as for API keys. A pre-registered client only by its owner                                                                                                                                          |
| Access token        | JWT signed with IMS's key: `iss` and `aud` IMS's public URL, `sub` the email, `uid` the user ID, `client_id`, `scope: [mcp]`                                                                                                  |
| Granted authority   | `ROLE_AI_AGENT` only, as for API keys, never the user's own roles                                                                                                                                                          |
| Revocation          | Checked on every call against the stored grant: `/oauth2/revoke`, or deleting the client in Settings, takes effect at once. A user deactivated or no longer an admin or supporter gets no new token on refresh          |
| Grants              | Authorization code with PKCE (required), and refresh tokens; no others, whatever a client registers for                                                                                                                    |
| Redirect URIs       | HTTPS, or HTTP to localhost (RFC 8252); matched exactly                                                                                                                                                                     |
| Public clients      | Registered with `token_endpoint_auth_method: none`. They refresh and revoke with `client_id` alone (Spring alone would need a PKCE verifier there), which OAuth 2.1 allows because refresh tokens rotate                    |
| Pre-registered      | `POST /oauth-clients` (admin, supporter): client ID `ims_…`, a secret shown once and stored as a BCrypt hash, `client_secret_basic` or `client_secret_post`. `GET` lists the caller's; `DELETE /oauth-clients/{id}` (owner or admin) removes the client and its grants |
| Handoff codes       | `oauth_handoffs` (`V7`): single-use, 60 seconds, stored as a SHA-256 hash. Bound to the request ID of the IMS session that sent the browser out, so a code minted for one browser can't sign in another (no session swap: an attacker can't connect a victim's app to the attacker's account). Admin and supporter tokens only; MCP tokens and API keys can't mint them. A refused code returns the browser to `/oauth/continue?error=expired` |
| Same site           | The web app and IMS must share a site (`ims.catuns.xyz` and `ims-api.catuns.xyz`, or localhost), so the browser sends IMS's session cookie (`SameSite=Lax` by default) on the form posts and redirects between them. Vercel preview URLs aren't on the site, so connectors sign in only through the real domain |
| Connected apps      | `GET /oauth-connections` lists the clients holding a live grant for the caller; `DELETE /oauth-connections/{clientId}` deletes the caller's grants and consent for one, so its tokens stop working at once and the next sign-in asks again. In Settings, Connected apps |
| Question bank calls | IMS relays only its own user tokens to the bank. For an MCP access token it signs a five-minute bank token for the same user (`uid`) with `ROLE_AI_AGENT`, as for an API key                                              |
| Logging             | `RequestLoggingFilter` records an OAuth agent call as `oauth:<client_id>`                                                                                                                                                  |

**Chains:** three, in order. The authorization server's endpoints (`-300`, sessions on; Spring skips CSRF on its own endpoints: the consent post is checked against the grant's `state`, and CORS lets only the web app's origin post to `/oauth2/authorize`, other endpoints keeping `jwt.security.cors`); the handoff `/oauth2/handoff` (`-200`, sessions on, signs users in as plain Spring Security users without a password because the grant stores the signed-in user as JSON, and changes the session ID); and the jwt starter's stateless main chain (`-100`), which accepts MCP access tokens as a second trusted issuer next to IMS's own (`ims`).

**Not yet:** rate limits on `/oauth2/register`; OpenID Connect (`/.well-known/openid-configuration`), which MCP clients do not need; the Streamable HTTP MCP transport (IMS serves the SSE transport).

---

**Spring Security filter chain:**
```java
@Bean
public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
    return http
        .csrf(csrf -> csrf.disable())           // Stateless API — CSRF not applicable
        .sessionManagement(sm -> sm.sessionCreationPolicy(STATELESS))
        .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
        .authorizeHttpRequests(auth -> auth
            .requestMatchers("/auth/login", "/auth/refresh").permitAll()
            .requestMatchers("/actuator/health").permitAll()
            .anyRequest().authenticated()
        )
        .build();
}
```

---

## Authorization (RBAC)

Role is embedded in the JWT and extracted on every request. `@PreAuthorize` annotations on service methods enforce access. Controller layer is role-agnostic.

### Role permission matrix

| Resource | `candidate` | `marketer` | `supporter` | `reviewer` | `admin` | `ai_agent` |
|---|---|---|---|---|---|---|
| Own user profile | read | read | read | read | full | — |
| All users | — | — | — | — | full | — |
| End clients | — | create/read/update | read | read | full (only admins set `nameMatchMode`) | read (unscoped) |
| Interview processes | own read | full | assigned read | — | full | — |
| Interview sessions | own read | full | assigned read | — | full | read (unscoped) |
| Session status transition | — | pre-interview states | post-interview outcomes | — | any | — |
| Questions (bank) | — | — | read (new ones through proposals) | read | full | read (unscoped) |
| Session questions and prep | own read, no notes | read | read any (notes included)/create/update/delete | read | full | read/create (unscoped — no update/delete) |
| Question proposals | — | — | assigned check/submit/read | read/approve/reject | full | check/submit/read (unscoped) |
| Feedback | — | read (submitted) | own read/create/update | — | read all submitted | — |
| Status history | — | read | — | — | full | — |
| Process timeline | — | read | — | — | full | — |

A user holding several roles gets the union. A proposer can read their own proposals (`GET /question-proposals/:id`). Approval posts the question to the question bank with the reviewer's own token, so the bank checks the role again (it maps `ROLE_REVIEWER` and `ROLE_ADMIN` to its write roles) and records the reviewer as the author; a supporter's or AI agent's token cannot create bank questions.

`ai_agent` reads are deliberately *not* scoped to the issuing supporter's own assignments (unlike `supporter`), but its write surface is narrower than any human role: only session-question linking and question proposals (REST, and the MCP tools `check_new_questions`, `propose_questions` and `list_session_proposals`), via an API key or an OAuth access token — see [API key authentication](#api-key-authentication) and [MCP over OAuth](#mcp-over-oauth).

### Service-layer enforcement example

```java
@Service
public class SessionStatusService {

    @PreAuthorize("""
        hasRole('ADMIN') or
        (hasRole('MARKETER') and #transition.isPreInterviewTransition()) or
        (hasRole('SUPPORTER') and #transition.isPostInterviewTransition() and @sessionService.isAssignedSupporter(#sessionId, authentication.name))
    """)
    public void transition(UUID sessionId, StatusTransition transition) {
        // ...
    }
}
```

### Data scoping (row-level security)

Role checks at the method level are not sufficient alone. Queries must also scope data to what the caller is permitted to see:

- **Candidate:** `WHERE candidate_id = :currentUserId`
- **Supporter:** `WHERE supporter_id = :currentUserId`
- **Marketer:** `WHERE marketer_id = :currentUserId` (for owned processes); all sessions within those processes
- **Admin:** No additional filter

This is implemented via Spring Data JPA Specifications passed in from the service layer based on the current user's role. Never rely solely on the frontend to hide data — all scoping is enforced on the backend.

### EduPulse prep

EduPulse candidates sign in there with Auth0, not with IMS. `GET /edupulse/prep` is the one IMS endpoint that accepts their EduPulse token, relayed by EduPulse's quiz-service.

- **Separate chain.** `/edupulse/**` has its own security filter chain and decoder (`EduPulseSecurityConfig`). Auth0 is not in `jwt.trust.issuers`, so its tokens get `401` everywhere else, and IMS tokens get `401` here.
- **Token.** Issuer `EDUPULSE_AUTH0_ISSUER`, audience `EDUPULSE_AUTH0_AUDIENCE`, permission `quiz:take`. Without an issuer the endpoint is closed.
- **Who it is.** The issuer and subject on the candidate's user row, linked by an admin or marketer from the account ID the candidate gives them. Never matched by email or name.
- **What it returns.** Question IDs in order. No client, round, session, note or text.

---

## Transport security

- **HTTPS enforced at ALB.** HTTP listener (port 80) redirects to HTTPS (port 443). ACM certificate covers `*.{domain}`.
- **Internal traffic** (ECS task to RDS, Redis, Kafka) runs within the private VPC subnet. Security groups restrict inbound access to known service ports only.
- **TLS on RDS and MSK.** `require_ssl = 1` on RDS parameter group. MSK `clientBrokerEncryption = TLS`.
- **HSTS header** set on all API responses: `Strict-Transport-Security: max-age=31536000; includeSubDomains`

---

## Input validation

All request DTOs annotated with Jakarta Bean Validation constraints:

```java
public record CreateSessionRequest(
    @NotNull UUID supporterId,
    @NotBlank @Size(max = 100) String round,
    @NotBlank @Size(max = 100) String mode,
    @Min(15) @Max(480) int durationMinutes,
    @NotNull @Future Instant scheduledAt,
    @Size(max = 2000) String description
) {}
```

Spring MVC automatically returns `400` with field-level error details on constraint violation. No custom validation code required for standard constraints.

**SQL injection:** Not possible. All database access via JPA/Hibernate with parameterised queries. No native SQL string concatenation permitted.

**Mass assignment:** Request DTOs are separate from JPA entities. Fields not in the DTO cannot be set via the API regardless of request body content.

---

## CORS

Configured per environment. Only the frontend domain is permitted.

```java
@Bean
public CorsConfigurationSource corsConfigurationSource() {
    CorsConfiguration config = new CorsConfiguration();
    config.setAllowedOrigins(List.of(frontendUrl));   // from env var
    config.setAllowedMethods(List.of("GET","POST","PATCH","DELETE","OPTIONS"));
    config.setAllowedHeaders(List.of("Authorization","Content-Type"));
    config.setAllowCredentials(true);
    config.setMaxAge(3600L);

    UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
    source.registerCorsConfiguration("/**", config);
    return source;
}
```

---

## Secrets management

All credentials in AWS Secrets Manager. No secrets in:
- Source code
- `.env` files
- ECS task definition environment variables (use `secrets` field, not `environment`)
- CloudWatch Logs
- GitHub Actions environment variables (use GitHub Secrets with OIDC role assumption)

**GitHub Actions → AWS authentication:** OIDC (no long-lived AWS credentials stored in GitHub):

```yaml
- uses: aws-actions/configure-aws-credentials@v4
  with:
    role-to-assume: arn:aws:iam::{account}:role/github-actions-deploy
    aws-region: us-east-1
```

---

## Rate limiting

Implemented at the ALB / application layer:

| Endpoint | Limit | Scope |
|---|---|---|
| `POST /auth/login` | 10 req/min | Per IP |
| `POST /auth/refresh` | 20 req/min | Per IP |
| All authenticated endpoints | 300 req/min | Per user (from JWT `sub`) |

Rate limit state stored in Redis. `429 Too Many Requests` returned with `Retry-After` header on breach.

Auth failure rate monitored via CloudWatch alarm (`auth.failures > 50/min` → high severity alert).

---

## OWASP Top 10 mitigations

| Risk | Mitigation |
|---|---|
| A01 Broken Access Control | `@PreAuthorize` on all service methods; data scoping in all queries; role extracted from JWT not request |
| A02 Cryptographic Failures | BCrypt for passwords; SHA-256 for API keys (256-bit `SecureRandom` key material, so slow salted hashing buys nothing); HS256 JWT; TLS on all connections; secrets in Secrets Manager |
| A03 Injection | JPA parameterised queries; Bean Validation on all inputs; no dynamic SQL |
| A04 Insecure Design | Separate DTOs from entities; immutable status history; feedback locked on submission |
| A05 Security Misconfiguration | CORS locked to frontend domain; HTTPS-only; security headers on all responses |
| A06 Vulnerable Components | Dependabot enabled on GitHub repo; weekly dependency update PRs |
| A07 Auth Failures | Rate limiting on auth endpoints; refresh token rotation; Redis blocklist on logout |
| A08 Software Integrity | Docker images built in CI from pinned base images; ECR image scanning enabled |
| A09 Logging Failures | Structured JSON logging; auth failures logged with IP; no sensitive data in logs |
| A10 SSRF | No user-supplied URLs fetched by the backend |

---

## Security headers

Added via Spring Boot filter on all responses:

```
Strict-Transport-Security: max-age=31536000; includeSubDomains
X-Content-Type-Options: nosniff
X-Frame-Options: DENY
Content-Security-Policy: default-src 'self'
Referrer-Policy: strict-origin-when-cross-origin
```

---

## Audit logging

Every state-changing operation logs the following at `INFO` level in structured JSON:

```json
{
  "audit": true,
  "action": "SESSION_STATUS_CHANGED",
  "userId": "uuid",
  "userRole": "supporter",
  "resourceType": "InterviewSession",
  "resourceId": "uuid",
  "before": "scheduled",
  "after": "in_review",
  "timestamp": "2024-02-15T15:00:00Z",
  "traceId": "x-ray-trace-id"
}
```

`STATUS_HISTORY` table provides durable audit trail for session transitions specifically. CloudWatch Logs provides full audit for all other operations with 90-day retention in production.
