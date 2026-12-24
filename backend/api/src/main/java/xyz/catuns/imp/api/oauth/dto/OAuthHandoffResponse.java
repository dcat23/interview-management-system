package xyz.catuns.imp.api.oauth.dto;

/**
 * A single-use code for {@code /oauth2/handoff}, valid for {@code expiresIn} seconds.
 * {@code handoffUrl} is where to send the browser: {@code /oauth2/handoff?code=...} on IMS's
 * public URL, the host whose session started the sign-in.
 */
public record OAuthHandoffResponse(String code, long expiresIn, String handoffUrl) {
}
