package xyz.catuns.imp.api.oauth;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import xyz.catuns.imp.api.oauth.dto.CreateOAuthClientRequest;
import xyz.catuns.imp.api.oauth.dto.OAuthClientCreatedResponse;
import xyz.catuns.imp.api.oauth.dto.OAuthClientResponse;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/oauth-clients")
@Tag(name = "OAuth clients", description = "Pre-registered OAuth clients for MCP connectors that ask for a client ID and secret")
@SecurityRequirement(name = "bearerAuth")
class OAuthClientController {

    private final OAuthClientService service;

    OAuthClientController(OAuthClientService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Create an OAuth client",
            description = "Creates a client owned by the caller, for the redirect URIs given. The client secret is "
                    + "returned exactly once, in this response. Admin and supporter roles.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Client created; secret included exactly once"),
            @ApiResponse(responseCode = "400", description = "Validation error, or a redirect URI that is not HTTPS or localhost"),
            @ApiResponse(responseCode = "403", description = "Insufficient role")
    })
    ResponseEntity<OAuthClientCreatedResponse> create(@Valid @RequestBody CreateOAuthClientRequest request,
                                                      Authentication authentication) {
        OAuthClientCreatedResponse created = service.create(request, authentication);
        return ResponseEntity.created(URI.create("/oauth-clients/" + created.id())).body(created);
    }

    @GetMapping
    @Operation(summary = "List own OAuth clients", description = "The caller's pre-registered clients, without secrets.")
    ResponseEntity<List<OAuthClientResponse>> list(Authentication authentication) {
        return ResponseEntity.ok(service.list(authentication));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete an OAuth client",
            description = "Deletes the client and its grants; its tokens stop working at once. Owner or admin.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Client deleted"),
            @ApiResponse(responseCode = "403", description = "Not the owner and not an admin"),
            @ApiResponse(responseCode = "404", description = "Client not found")
    })
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String id) {
        service.delete(id);
    }
}
