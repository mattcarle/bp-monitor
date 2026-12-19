package com.carle7.bpmonitor.auth.api;

import com.carle7.bpmonitor.auth.ReturnTo;
import com.carle7.bpmonitor.auth.api.Dtos.PendingProfile;
import com.carle7.bpmonitor.auth.api.Dtos.SessionStatus;
import com.carle7.bpmonitor.auth.api.Dtos.UserInfo;
import com.carle7.bpmonitor.config.AppProperties;
import com.carle7.bpmonitor.config.OidcConfig;
import com.carle7.bpmonitor.user.AppUserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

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

    public AuthApiController(AppUserRepository users, AppProperties props) {
        this.users = users;
        this.props = props;
    }

    @GetMapping("/status")
    public SessionStatus status(Authentication authentication) {
        String accountUrl = props.oidc().issuer() + "/account";
        if (authentication == null || authentication instanceof AnonymousAuthenticationToken
                || !authentication.isAuthenticated()) {
            return new SessionStatus(null, null, accountUrl);
        }
        UserInfo user = users.findByExternalId(authentication.getName()).map(UserInfo::of).orElse(null);
        PendingProfile pending = null;
        if (user == null && authentication.getPrincipal() instanceof OidcUser oidc) {
            pending = new PendingProfile(oidc.getEmail(), oidc.getFullName());
        }
        return new SessionStatus(user, pending, accountUrl);
    }

    /**
     * Starts a login: remembers where to come back to, then redirects to the identity provider.
     * {@code register} opens its registration form instead of the login form.
     */
    @GetMapping("/login")
    public void login(@RequestParam(required = false) String returnTo, @RequestParam(required = false) String register,
                      HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (ReturnTo.isSafe(returnTo)) {
            request.getSession(true).setAttribute(ReturnTo.ATTRIBUTE, returnTo);
        } else if (request.getSession(false) != null) {
            request.getSession(false).removeAttribute(ReturnTo.ATTRIBUTE);
        }
        // Absolute, because the app is served under a path prefix that the edge proxy strips.
        response.sendRedirect(props.baseUrl() + OidcConfig.AUTHORIZATION_PATH + "/" + OidcConfig.REGISTRATION_ID
                + (register != null ? "?register=1" : ""));
    }

    /** Opens the identity provider's "forgot password" form (themed for this app). Nothing about the user is sent. */
    @GetMapping("/forgot-password")
    public void forgotPassword(HttpServletResponse response) throws IOException {
        response.sendRedirect(props.oidc().issuer() + "/login-actions/reset-credentials?client_id="
                + URLEncoder.encode(props.oidc().clientId(), StandardCharsets.UTF_8));
    }
}
