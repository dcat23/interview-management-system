package xyz.catuns.imp.api.apikey;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import xyz.catuns.imp.api.apikey.entity.ApiKey;
import xyz.catuns.imp.api.apikey.repository.ApiKeyRepository;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.repository.UserRepository;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

/**
 * Authenticates AI-agent requests over two transports, both resolving to the same {@link ApiKey}
 * row and granting the same single authority, {@code ROLE_AI_AGENT} — never the owning supporter's
 * own role:
 * <ul>
 *   <li>{@code X-API-Key: <raw key>} — the original self-service credential, an opaque
 *       {@code aik_}-prefixed random string, hashed and looked up via {@link ApiKeyRepository}.
 *       For direct REST/programmatic callers.</li>
 *   <li>{@code Authorization: Bearer <jwt>} — a JWT wrapping the same key's id, issued alongside
 *       the raw key at creation time (see {@link ApiKeyService#create}) and validated via
 *       {@link ApiKeyTokenProvider}. Added for MCP hosted connectors (Claude, Perplexity), whose
 *       "add connector" UI only exposes a bearer-token-shaped auth field, not a custom header.</li>
 * </ul>
 * The two transports never collide: {@code X-API-Key} is unambiguous by name and always validated
 * strictly, while a bearer token that fails API-key validation (wrong signature, no matching row)
 * is treated as "not one of ours" and passed through untouched rather than rejected —
 * {@code JwtTokenValidatorFilter} gets the next look, so a genuine human JWT on that same header
 * still authenticates normally.
 * <p>
 * Positioned before the starter's {@code BearerTokenAuthenticationFilter} (see SecurityConfig):
 * once this filter sets an Authentication, IMS's bearer token resolver returns no token, so the
 * user-token check skips.
 * <p>
 * An invalid, revoked, or expired key is a {@link BadCredentialsException}. With an entry point
 * set (as SecurityConfig does), it becomes the starter's 401 ProblemDetail, the same shape as
 * a bad user token; without one it is thrown.
 */
@RequiredArgsConstructor
public class ApiKeyAuthFilter extends OncePerRequestFilter {

    public static final String API_KEY_HEADER = "X-API-Key";
    public static final String AI_AGENT_AUTHORITY = "ROLE_AI_AGENT";

    private static final String AUTHORIZATION_HEADER = "Authorization";
    private static final String BEARER_PREFIX = "Bearer ";

    private final ApiKeyRepository apiKeyRepository;
    private final ApiKeyTokenProvider apiKeyTokenProvider;
    private final UserRepository userRepository;
    private AuthenticationEntryPoint authenticationEntryPoint;

    public void setAuthenticationEntryPoint(AuthenticationEntryPoint authenticationEntryPoint) {
        this.authenticationEntryPoint = authenticationEntryPoint;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        ApiKey apiKey;
        try {
            apiKey = resolveApiKey(request);
        } catch (AuthenticationException e) {
            if (authenticationEntryPoint == null) {
                throw e;
            }
            SecurityContextHolder.clearContext();
            authenticationEntryPoint.commence(request, response, e);
            return;
        }
        if (apiKey == null) {
            filterChain.doFilter(request, response);
            return;
        }

        User owner = userRepository.findById(apiKey.getOwnerId()).orElse(null);
        if (owner == null) {
            BadCredentialsException e = new BadCredentialsException("API key owner not found");
            if (authenticationEntryPoint == null) {
                throw e;
            }
            authenticationEntryPoint.commence(request, response, e);
            return;
        }

        // The owner is the principal, so the name is the owner's email and tokens IMS signs for
        // this caller (to the question bank) carry the owner's user ID.
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                owner, null, List.of(new SimpleGrantedAuthority(AI_AGENT_AUTHORITY)));
        // Carries the specific ApiKey id (not just the owning user) for RequestLoggingFilter's
        // access log — traceable back to the key that made the call, per docs/observability.md.
        authentication.setDetails(apiKey.getId());
        SecurityContextHolder.getContext().setAuthentication(authentication);

        filterChain.doFilter(request, response);
    }

    /**
     * {@code X-API-Key}, if present, is authoritative and validated strictly. Otherwise, an
     * {@code Authorization: Bearer} token is tried as an API-key JWT: {@code null} means "not
     * ours," so the request falls through to the user-token check; an API-key JWT whose key is
     * unknown, revoked or expired is rejected.
     */
    private ApiKey resolveApiKey(HttpServletRequest request) {
        String rawKey = request.getHeader(API_KEY_HEADER);
        if (StringUtils.hasText(rawKey)) {
            return resolveRawKey(rawKey);
        }

        String authorization = request.getHeader(AUTHORIZATION_HEADER);
        if (StringUtils.hasText(authorization) && authorization.startsWith(BEARER_PREFIX)) {
            return apiKeyTokenProvider.validate(authorization.substring(BEARER_PREFIX.length()));
        }
        return null;
    }

    private ApiKey resolveRawKey(String rawKey) {
        ApiKey apiKey = apiKeyRepository.findByKeyHash(ApiKeyGenerator.hash(rawKey))
                .orElseThrow(() -> new BadCredentialsException("Invalid API key"));

        if (apiKey.isRevoked()) {
            throw new BadCredentialsException("API key has been revoked");
        }
        if (apiKey.getExpiresAt().isBefore(Instant.now())) {
            throw new BadCredentialsException("API key has expired");
        }

        apiKey.setLastUsedAt(Instant.now());
        return apiKeyRepository.save(apiKey);
    }

    /**
     * Skip if authentication is already present.
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return SecurityContextHolder.getContext().getAuthentication() != null;
    }
}