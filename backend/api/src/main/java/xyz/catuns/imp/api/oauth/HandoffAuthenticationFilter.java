package xyz.catuns.imp.api.oauth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.authentication.AbstractAuthenticationProcessingFilter;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.util.StringUtils;

/**
 * {@code GET /oauth2/handoff?code=...}: signs the browser's IMS session in with a handoff code
 * from the web app ({@link OAuthHandoffs}), then resumes the saved {@code /oauth2/authorize}
 * request. The code must have been minted for the request ID this session sent the browser out
 * with ({@link WebSignInEntryPoint}); otherwise, or if it is unknown, used or expired, the browser
 * goes back to the web app with {@code error=expired}.
 */
final class HandoffAuthenticationFilter extends AbstractAuthenticationProcessingFilter {

    static final String HANDOFF_PATH = "/oauth2/handoff";

    private final OAuthHandoffs handoffs;
    private final UserDetailsService users;

    HandoffAuthenticationFilter(OAuthHandoffs handoffs, UserDetailsService users, OAuthProperties properties) {
        super(PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, HANDOFF_PATH));
        this.handoffs = handoffs;
        this.users = users;
        // Not used: attemptAuthentication authenticates the code itself.
        setAuthenticationManager(authentication -> {
            throw new IllegalStateException("not used");
        });
        setSecurityContextRepository(new HttpSessionSecurityContextRepository());
        setSessionAuthenticationStrategy(new ChangeSessionIdAuthenticationStrategy());
        SavedRequestAwareAuthenticationSuccessHandler success = new SavedRequestAwareAuthenticationSuccessHandler();
        success.setDefaultTargetUrl(properties.webUrl());
        setAuthenticationSuccessHandler(success);
        setAuthenticationFailureHandler(new SimpleUrlAuthenticationFailureHandler(properties.continuePage() + "?error=expired"));
    }

    @Override
    public Authentication attemptAuthentication(HttpServletRequest request, HttpServletResponse response)
            throws AuthenticationException {
        String code = request.getParameter("code");
        HttpSession session = request.getSession(false);
        Object expected = session == null ? null : session.getAttribute(WebSignInEntryPoint.REQUEST_ATTRIBUTE);
        if (!StringUtils.hasText(code) || !(expected instanceof String requestId)) {
            throw new BadCredentialsException("No sign-in in progress in this session");
        }
        OAuthHandoffs.Redeemed redeemed = handoffs.redeem(code)
                .orElseThrow(() -> new BadCredentialsException("Unknown, used or expired handoff code"));
        if (!MessageDigest.isEqual(requestId.getBytes(StandardCharsets.UTF_8),
                redeemed.requestId().getBytes(StandardCharsets.UTF_8))) {
            throw new BadCredentialsException("Handoff code was issued for another sign-in");
        }
        session.removeAttribute(WebSignInEntryPoint.REQUEST_ATTRIBUTE);

        UserDetails user = users.loadUserByUsername(redeemed.email());
        if (!user.isEnabled() || !user.isAccountNonLocked() || !user.isAccountNonExpired()) {
            throw new DisabledException("Account disabled");
        }
        return UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities());
    }
}
