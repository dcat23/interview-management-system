package xyz.catuns.imp.api.oauth;

import java.io.IOException;
import java.util.Base64;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.keygen.Base64StringKeyGenerator;
import org.springframework.security.crypto.keygen.StringKeyGenerator;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Not signed in at {@code /oauth2/authorize}: send the browser to the web app's
 * {@code /oauth/continue} to sign in there. The request ID it carries is kept in this session, so
 * only a handoff code minted for it signs this session in ({@link HandoffAuthenticationFilter}).
 * Spring has already saved the authorize request in the session, to resume after sign-in.
 */
final class WebSignInEntryPoint implements AuthenticationEntryPoint {

    static final String REQUEST_ATTRIBUTE = WebSignInEntryPoint.class.getName() + ".REQUEST";

    private final String continuePage;
    private final StringKeyGenerator requestIds = new Base64StringKeyGenerator(Base64.getUrlEncoder().withoutPadding(), 24);

    WebSignInEntryPoint(String continuePage) {
        this.continuePage = continuePage;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        String requestId = requestIds.generateKey();
        request.getSession().setAttribute(REQUEST_ATTRIBUTE, requestId);
        response.sendRedirect(UriComponentsBuilder.fromUriString(continuePage)
                .queryParam("request", requestId)
                .build().toUriString());
    }
}
