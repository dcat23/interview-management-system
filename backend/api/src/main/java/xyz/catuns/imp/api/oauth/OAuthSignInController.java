package xyz.catuns.imp.api.oauth;

import java.util.List;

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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import xyz.catuns.imp.api.oauth.dto.OAuthAppResponse;
import xyz.catuns.imp.api.oauth.dto.OAuthConnectionResponse;
import xyz.catuns.imp.api.oauth.dto.OAuthHandoffRequest;
import xyz.catuns.imp.api.oauth.dto.OAuthHandoffResponse;

/** The web app's side of OAuth sign-in and consent, and connected apps. Admin and supporter roles. */
@RestController
@Tag(name = "OAuth sign-in", description = "Web app sign-in and consent for MCP connectors, and connected apps")
@SecurityRequirement(name = "bearerAuth")
class OAuthSignInController {

    private final OAuthHandoffs handoffs;
    private final OAuthConnections connections;

    OAuthSignInController(OAuthHandoffs handoffs, OAuthConnections connections) {
        this.handoffs = handoffs;
        this.connections = connections;
    }

    @PostMapping("/oauth-handoffs")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Hand a web app sign-in to the OAuth session",
            description = "A single-use code, valid for 60 seconds, that signs the caller in at "
                    + "/oauth2/handoff, in the browser session that was sent out with this request ID.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Code issued"),
            @ApiResponse(responseCode = "400", description = "Missing or malformed request ID"),
            @ApiResponse(responseCode = "403", description = "Insufficient role")
    })
    OAuthHandoffResponse handoff(@Valid @RequestBody OAuthHandoffRequest request, Authentication authentication) {
        return handoffs.create(request.request(), authentication);
    }

    @GetMapping("/oauth-apps/{clientId}")
    @Operation(summary = "Describe a client asking for access", description = "For the consent page.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The client"),
            @ApiResponse(responseCode = "404", description = "No such client")
    })
    OAuthAppResponse app(@PathVariable String clientId) {
        return connections.app(clientId);
    }

    @GetMapping("/oauth-connections")
    @Operation(summary = "List connected apps", description = "Clients holding a live grant for the caller.")
    ResponseEntity<List<OAuthConnectionResponse>> connections(Authentication authentication) {
        return ResponseEntity.ok(connections.list(authentication));
    }

    @DeleteMapping("/oauth-connections/{clientId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Disconnect an app",
            description = "Deletes the caller's grants and consent for the client; its tokens stop working at once.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Disconnected"),
            @ApiResponse(responseCode = "404", description = "No connection to that client")
    })
    void disconnect(@PathVariable String clientId, Authentication authentication) {
        connections.disconnect(clientId, authentication);
    }
}
