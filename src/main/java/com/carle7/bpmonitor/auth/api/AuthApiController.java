package com.carle7.bpmonitor.auth.api;

import com.carle7.bpmonitor.demo.DemoAccount;
import com.carle7.bpmonitor.auth.PasskeyLookup;
import com.carle7.bpmonitor.auth.ReturnTo;
import com.carle7.bpmonitor.auth.api.Dtos.PendingProfile;
import com.carle7.bpmonitor.auth.api.Dtos.SessionStatus;
import com.carle7.bpmonitor.auth.api.Dtos.UserInfo;
import com.carle7.bpmonitor.config.AppProperties;
import com.carle7.bpmonitor.config.OidcConfig;
import com.carle7.bpmonitor.user.AppUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * Public authentication endpoints. Logging in itself happens at the shared identity provider: the browser is sent
 * to {@code /api/auth/login}, then on to the provider, and comes back through Spring Security's callback (see
 * SecurityConfig). Logout is {@code POST /api/auth/logout}, also in SecurityConfig.
 */
@RestController
@RequestMapping("/api/auth")
public class AuthApiController {

    private final AppUserRepository users;
    private final AppProperties props;
    private final DemoAccount demo;

    public AuthApiController(AppUserRepository users, AppProperties props, DemoAccount demo) {
        this.demo = demo;
        this.users = users;
        this.props = props;
    }

    @GetMapping("/status")
    public SessionStatus status(Authentication authentication, HttpServletRequest request) {
        if (authentication == null || authentication instanceof AnonymousAuthenticationToken
                || !authentication.isAuthenticated()) {
            return new SessionStatus(null, null, false);
        }
        UserInfo user = users.findByExternalId(authentication.getName()).map(u -> UserInfo.of(u, demo.isDemo(u))).orElse(null);
        PendingProfile pending = null;
        if (user == null && authentication.getPrincipal() instanceof OidcUser oidc) {
            pending = new PendingProfile(oidc.getEmail(), oidc.getFullName());
        }
        HttpSession session = request.getSession(false);
        boolean hasPasskey = session != null && Boolean.TRUE.equals(session.getAttribute(PasskeyLookup.ATTRIBUTE));
        return new SessionStatus(user, pending, hasPasskey);
    }

    /**
     * Starts a login: remembers where to come back to, then redirects to the identity provider.
     * {@code register} opens its registration form instead of the login form; {@code passkey} also asks it to let the
     * user add a passkey (an application-initiated action, run after login if they are not logged in there yet).
     */
    @GetMapping("/login")
    public void login(@RequestParam(required = false) String returnTo, @RequestParam(required = false) String register,
                      @RequestParam(required = false) String passkey, HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (ReturnTo.isSafe(returnTo)) {
            request.getSession(true).setAttribute(ReturnTo.ATTRIBUTE, returnTo);
        } else if (request.getSession(false) != null) {
            request.getSession(false).removeAttribute(ReturnTo.ATTRIBUTE);
        }
        // Absolute, because the app is served under a path prefix that the edge proxy strips.
        response.sendRedirect(props.baseUrl() + OidcConfig.AUTHORIZATION_PATH + "/" + OidcConfig.REGISTRATION_ID
                + (register != null ? "?register=1" : passkey != null ? "?passkey=1" : ""));
    }
}
