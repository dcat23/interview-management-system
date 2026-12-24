/**
 * [oauth-connection]
 *
 * Matches OAuthConnectionResponse (oauth/dto/OAuthConnectionResponse.java): an
 * app (MCP connector) holding a live grant for the current user.
 * `lastTokenAt` is when it last got an access token (sign-in or refresh).
 */
export interface OAuthConnection {
  clientId: string;
  name: string;
  scopes: string[];
  preRegistered: boolean;
  connectedAt: string | null;
  lastTokenAt: string | null;
}

/**
 * Matches OAuthAppResponse (oauth/dto/OAuthAppResponse.java): what the
 * consent page shows about a client asking for access. A self-registered
 * client chose its own name, so the redirect hosts are the better clue to
 * who it is.
 */
export interface OAuthApp {
  clientId: string;
  name: string;
  redirectHosts: string[];
  preRegistered: boolean;
  /** The backend's /oauth2/authorize on its public URL: where the consent forms post. */
  authorizeUrl: string;
}

/**
 * Matches OAuthHandoffResponse (oauth/dto/OAuthHandoffResponse.java): a
 * single-use code for the backend's /oauth2/handoff.
 */
export interface OAuthHandoff {
  code: string;
  expiresIn: number;
  /** /oauth2/handoff?code=... on the backend's public URL: where to send the browser. */
  handoffUrl: string;
}
