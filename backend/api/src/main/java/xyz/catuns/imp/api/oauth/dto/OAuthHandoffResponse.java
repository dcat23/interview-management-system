package xyz.catuns.imp.api.oauth.dto;

/** A single-use code for {@code /oauth2/handoff}, valid for {@code expiresIn} seconds. */
public record OAuthHandoffResponse(String code, long expiresIn) {
}
