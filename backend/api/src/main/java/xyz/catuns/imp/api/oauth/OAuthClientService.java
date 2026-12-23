package xyz.catuns.imp.api.oauth;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.keygen.Base64StringKeyGenerator;
import org.springframework.security.crypto.keygen.StringKeyGenerator;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.catuns.imp.api.oauth.dto.CreateOAuthClientRequest;
import xyz.catuns.imp.api.oauth.dto.OAuthClientCreatedResponse;
import xyz.catuns.imp.api.oauth.dto.OAuthClientResponse;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.repository.UserRepository;
import xyz.catuns.spring.base.exception.controller.BadRequestException;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Pre-registered OAuth clients: for an MCP connector that asks for a client ID and secret rather
 * than registering itself. Each belongs to the supporter who created it: only they can sign in
 * through it ({@link AuthorizeAccess}), and only they or an admin can delete it. Deleting one ends
 * its grants, and its access tokens stop working at once ({@link McpAccessTokens}).
 */
@Service("oauthClientService")
public class OAuthClientService {

    private static final String CLIENT_ID_PREFIX = "ims_";

    private final RegisteredClientRepository clients;
    private final OAuthClientOwners owners;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final OAuthProperties properties;
    private final StringKeyGenerator clientIds = new Base64StringKeyGenerator(Base64.getUrlEncoder().withoutPadding(), 18);
    private final StringKeyGenerator secrets = new Base64StringKeyGenerator(Base64.getUrlEncoder().withoutPadding(), 32);

    OAuthClientService(RegisteredClientRepository clients, OAuthClientOwners owners, UserRepository users,
                       PasswordEncoder passwordEncoder, OAuthProperties properties) {
        this.clients = clients;
        this.owners = owners;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @PreAuthorize("hasAnyRole('ADMIN','SUPPORTER')")
    @Transactional
    public OAuthClientCreatedResponse create(CreateOAuthClientRequest request, Authentication authentication) {
        String invalid = RedirectUris.firstInvalid(request.redirectUris());
        if (invalid != null) {
            throw new BadRequestException("Redirect URIs must be HTTPS, or HTTP to localhost: " + invalid);
        }
        UUID ownerId = userId(authentication.getName());
        String secret = secrets.generateKey();
        Instant now = Instant.now();
        RegisteredClient client = McpClients.restrict(RegisteredClient.withId(UUID.randomUUID().toString()), McpClients.tokenSettings(properties))
                .clientId(CLIENT_ID_PREFIX + clientIds.generateKey())
                .clientIdIssuedAt(now)
                .clientSecret(passwordEncoder.encode(secret))
                .clientName(request.name().trim())
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
                .redirectUris(uris -> uris.addAll(request.redirectUris().stream().map(String::trim).toList()))
                .build();
        clients.save(client);
        owners.add(client.getId(), ownerId);
        return new OAuthClientCreatedResponse(client.getId(), client.getClientName(), client.getClientId(), secret,
                List.copyOf(client.getRedirectUris()), properties.issuer(), now);
    }

    @PreAuthorize("hasAnyRole('ADMIN','SUPPORTER')")
    @Transactional(readOnly = true)
    public List<OAuthClientResponse> list(Authentication authentication) {
        return owners.ownedBy(userId(authentication.getName())).stream()
                .map(clients::findById)
                .filter(Objects::nonNull)
                .map(OAuthClientService::response)
                .toList();
    }

    @PreAuthorize("hasRole('ADMIN') or @oauthClientService.isOwner(#id, authentication.name)")
    @Transactional
    public void delete(String id) {
        if (clients.findById(id) == null || owners.ownerId(id).isEmpty()) {
            // Only pre-registered clients are managed here.
            throw new NotFoundException("OAuth client not found");
        }
        owners.deleteClient(id);
    }

    public boolean isOwner(String id, String email) {
        UUID userId = users.findByEmail(email).map(User::getId).orElse(null);
        return userId != null && owners.ownerId(id).map(userId::equals).orElse(false);
    }

    private UUID userId(String email) {
        return users.findByEmail(email).map(User::getId)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    private static OAuthClientResponse response(RegisteredClient client) {
        return new OAuthClientResponse(client.getId(), client.getClientName(), client.getClientId(),
                List.copyOf(client.getRedirectUris()), client.getClientIdIssuedAt());
    }
}
