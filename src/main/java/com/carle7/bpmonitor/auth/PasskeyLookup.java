package com.carle7.bpmonitor.auth;

import com.carle7.bpmonitor.config.AppProperties;
import com.carle7.bpmonitor.config.OidcConfig;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Whether the logged-in user already has a passkey, asked of the identity provider's account API with the user's own
 * access token. (The login token does not say how the user signed in: a passkey login goes through the same step as a
 * password one.) Used to hide "Create Passkey" from people who have one.
 */
@Component
public class PasskeyLookup {

    /** Session attribute holding the answer ({@code Boolean}), set at login. */
    public static final String ATTRIBUTE = "bpmonitor.hasPasskey";
    static final String PASSKEY_CREDENTIAL_TYPE = "webauthn-passwordless";

    private static final Logger log = LoggerFactory.getLogger(PasskeyLookup.class);

    private final OAuth2AuthorizedClientService clients;
    private final AppProperties props;
    private final RestClient http;

    public PasskeyLookup(OAuth2AuthorizedClientService clients, AppProperties props) {
        this.clients = clients;
        this.props = props;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(3000);
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    /** True or false, or false if it could not be found out (the link then simply stays visible). */
    public boolean hasPasskey(Authentication authentication) {
        try {
            OAuth2AuthorizedClient client =
                    clients.loadAuthorizedClient(OidcConfig.REGISTRATION_ID, authentication.getName());
            if (client == null) {
                return false;
            }
            JsonNode credentials = http.get()
                    .uri(props.oidc().issuer() + "/account/credentials")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + client.getAccessToken().getTokenValue())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(JsonNode.class);
            return containsPasskey(credentials);
        } catch (RuntimeException e) {
            log.warn("Could not check for a passkey: {}", e.getMessage());
            return false;
        }
    }

    /** The account API lists credentials grouped by type; a passkey is a non-empty {@code webauthn-passwordless} group. */
    static boolean containsPasskey(JsonNode credentials) {
        if (credentials == null || !credentials.isArray()) {
            return false;
        }
        for (JsonNode group : credentials) {
            if (PASSKEY_CREDENTIAL_TYPE.equals(group.path("type").asText())
                    && group.path("userCredentialMetadatas").size() > 0) {
                return true;
            }
        }
        return false;
    }
}
