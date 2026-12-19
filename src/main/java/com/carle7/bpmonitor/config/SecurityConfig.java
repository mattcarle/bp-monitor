package com.carle7.bpmonitor.config;

import com.carle7.bpmonitor.auth.LinkingOidcUserService;
import com.carle7.bpmonitor.auth.PasskeyLookup;
import com.carle7.bpmonitor.auth.ReturnTo;
import com.carle7.bpmonitor.auth.api.Dtos.LogoutResult;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestCustomizers;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Login is delegated to the shared identity provider (OpenID Connect, authorization-code flow with PKCE); the app keeps
 * a session-cookie session for a same-origin single-page app.
 * CSRF: Spring sets an XSRF-TOKEN cookie that the SPA echoes back in the X-XSRF-TOKEN header.
 */
@Configuration
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    // Scopes the CSRF cookie to this app's path prefix (same as server.servlet.session.cookie.path),
    // since it shares a domain with other apps behind carle7-edge.
    @Value("${app.base-path}")
    private String appBasePath;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper mapper, AppProperties props,
                                                   ClientRegistrationRepository registrations,
                                                   LinkingOidcUserService oidcUserService,
                                                   PasskeyLookup passkeys) throws Exception {
        CookieCsrfTokenRepository csrfTokenRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrfTokenRepository.setCookiePath(appBasePath);

        http
            .csrf(csrf -> csrf
                .csrfTokenRepository(csrfTokenRepository)
                .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
            .addFilterAfter(new CsrfCookieFilter(), BasicAuthenticationFilter.class)
            .authorizeHttpRequests(auth -> auth
                // public: the login start/status API and the reminder opt-out (the SPA itself is served by the
                // frontend's Caddy). The identity provider's callback is handled by the oauth2Login filter.
                .requestMatchers("/api/auth/**", "/api/reminders/off", "/error", "/actuator/health").permitAll()
                .anyRequest().authenticated())
            .oauth2Login(login -> login
                .authorizationEndpoint(endpoint -> endpoint
                    .baseUri(OidcConfig.AUTHORIZATION_PATH)
                    .authorizationRequestResolver(authorizationRequestResolver(registrations)))
                .redirectionEndpoint(endpoint -> endpoint.baseUri(OidcConfig.CALLBACK_PATH + "/*"))
                .userInfoEndpoint(info -> info.oidcUserService(oidcUserService))
                // Back to the page the user was heading for (see ReturnTo), under the app's public base URL.
                .successHandler((request, response, authentication) -> {
                    HttpSession session = request.getSession(false);
                    if (session != null) {
                        // asked once per login, while the access token is fresh; shown by the app as "Create Passkey" or not
                        session.setAttribute(PasskeyLookup.ATTRIBUTE, passkeys.hasPasskey(authentication));
                    }
                    String returnTo = session == null ? null : (String) session.getAttribute(ReturnTo.ATTRIBUTE);
                    if (session != null) {
                        session.removeAttribute(ReturnTo.ATTRIBUTE);
                    }
                    // Keycloak adds kc_action_status when it has just run an application-initiated action (the passkey
                    // setup); "success" is shown as a confirmation on the home page.
                    if ("success".equals(request.getParameter("kc_action_status"))) {
                        response.sendRedirect(props.baseUrl() + "/?passkey=added");
                        return;
                    }
                    response.sendRedirect(props.baseUrl() + (ReturnTo.isSafe(returnTo) ? returnTo : "/"));
                })
                .failureHandler((request, response, exception) -> {
                    log.warn("Login failed: {}", exception.getMessage());
                    response.sendRedirect(props.baseUrl() + "/login?error=1");
                }))
            .logout(logout -> logout
                .logoutUrl("/api/auth/logout")
                // Also ends the identity provider's session; otherwise "Log in" would sign straight back in.
                // The SPA navigates to the returned URL (a fetch can't follow a cross-site redirect).
                .logoutSuccessHandler((request, response, authentication) -> {
                    String back = props.baseUrl() + "/login";
                    String url = back;
                    if (authentication != null && authentication.getPrincipal() instanceof OidcUser oidc
                            && oidc.getIdToken() != null) {
                        url = props.oidc().issuer() + "/protocol/openid-connect/logout?id_token_hint="
                                + encode(oidc.getIdToken().getTokenValue()) + "&post_logout_redirect_uri=" + encode(back);
                    }
                    writeJson(mapper, response, HttpStatus.OK, new LogoutResult(url));
                }))
            // API clients get a 401 instead of a redirect to a login page.
            .exceptionHandling(ex -> ex.defaultAuthenticationEntryPointFor(
                    new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                    request -> request.getRequestURI().startsWith("/api/")));
        return http.build();
    }

    /**
     * Adds PKCE; for {@code ?register=1} sends the user to the identity provider's registration form; for
     * {@code ?passkey=1} asks it to run its "register a passkey" action.
     */
    private static OAuth2AuthorizationRequestResolver authorizationRequestResolver(ClientRegistrationRepository registrations) {
        DefaultOAuth2AuthorizationRequestResolver delegate =
                new DefaultOAuth2AuthorizationRequestResolver(registrations, OidcConfig.AUTHORIZATION_PATH);
        delegate.setAuthorizationRequestCustomizer(OAuth2AuthorizationRequestCustomizers.withPkce());
        return new OAuth2AuthorizationRequestResolver() {
            @Override
            public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
                return customize(delegate.resolve(request), request);
            }

            @Override
            public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String clientRegistrationId) {
                return customize(delegate.resolve(request, clientRegistrationId), request);
            }

            private OAuth2AuthorizationRequest customize(OAuth2AuthorizationRequest authorization, HttpServletRequest request) {
                if (authorization == null) {
                    return authorization;
                }
                if (request.getParameter("passkey") != null) {
                    // Keycloak's application-initiated action: after (any needed) login, show its passkey registration page.
                    return OAuth2AuthorizationRequest.from(authorization)
                            .additionalParameters(extra -> extra.put("kc_action", "webauthn-register-passwordless")).build();
                }
                if (request.getParameter("register") == null) {
                    return authorization;
                }
                // Keycloak's registration page takes the same parameters as its login page (it ignores prompt=create).
                String registrations = authorization.getAuthorizationUri().replaceFirst("/auth$", "/registrations");
                return OAuth2AuthorizationRequest.from(authorization).authorizationUri(registrations).build();
            }
        };
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static void writeJson(ObjectMapper mapper, HttpServletResponse response, HttpStatus status, Object body)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        mapper.writeValue(response.getWriter(), body);
    }

    /** Spring generates the CSRF token lazily; touching it makes sure the cookie is issued/refreshed. */
    private static final class CsrfCookieFilter extends OncePerRequestFilter {
        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            CsrfToken token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
            if (token != null) {
                token.getToken();
            }
            chain.doFilter(request, response);
        }
    }
}
