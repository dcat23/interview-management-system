package xyz.catuns.imp.api.oauth;

import java.net.URI;
import java.util.Collection;
import java.util.Set;

/**
 * Which redirect URIs a client may register: HTTPS, or HTTP to this machine for a local agent
 * (RFC 8252). No fragments. The authorization server then matches them exactly.
 */
final class RedirectUris {

    private static final Set<String> LOOPBACK = Set.of("localhost", "127.0.0.1", "[::1]", "::1");

    private RedirectUris() {
    }

    /** The first URI that is not allowed, or {@code null} if all are. */
    static String firstInvalid(Collection<String> uris) {
        for (String uri : uris) {
            if (!allowed(uri)) {
                return uri;
            }
        }
        return null;
    }

    static boolean allowed(String value) {
        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (uri.getFragment() != null || uri.getHost() == null || uri.getUserInfo() != null) {
            return false;
        }
        if ("https".equalsIgnoreCase(uri.getScheme())) {
            return true;
        }
        return "http".equalsIgnoreCase(uri.getScheme()) && LOOPBACK.contains(uri.getHost().toLowerCase());
    }
}
