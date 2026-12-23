/**
 * [oauth-client]
 *
 * Matches OAuthClientResponse on the backend (oauth/dto/OAuthClientResponse.java):
 * a pre-registered OAuth client for an MCP connector that asks for a client ID
 * and secret. Listing never includes the secret.
 */
export interface OAuthClient {
  id: string;
  name: string;
  clientId: string;
  redirectUris: string[];
  createdAt: string;
}

/**
 * Matches OAuthClientCreatedResponse (oauth/dto/OAuthClientCreatedResponse.java).
 * Returned exactly once from POST /oauth-clients: `clientSecret` can't be
 * retrieved again. `authorizationServer` is IMS's OAuth issuer; the MCP server
 * URL is `${authorizationServer}/mcp/sse`.
 */
export interface OAuthClientCreated extends OAuthClient {
  clientSecret: string;
  authorizationServer: string;
}
