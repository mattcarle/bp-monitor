package com.carle7.bpmonitor.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class PasskeyLookupTest {

    private static boolean parse(String json) throws Exception {
        return PasskeyLookup.containsPasskey(new ObjectMapper().readTree(json));
    }

    @Test
    void aPasskeyIsAFilledPasswordlessGroup() throws Exception {
        assertThat(parse("[{\"type\":\"password\",\"userCredentialMetadatas\":[{}]},"
                + "{\"type\":\"webauthn-passwordless\",\"userCredentialMetadatas\":[{\"credential\":{}}]}]")).isTrue();
    }

    @Test
    void anEmptyPasswordlessGroupMeansNone() throws Exception {
        assertThat(parse("[{\"type\":\"password\",\"userCredentialMetadatas\":[{}]},"
                + "{\"type\":\"webauthn-passwordless\",\"userCredentialMetadatas\":[]}]")).isFalse();
    }

    @Test
    void securityKeys2faDoNotCount() throws Exception {
        assertThat(parse("[{\"type\":\"webauthn\",\"userCredentialMetadatas\":[{}]}]")).isFalse();
    }

    @Test
    void unexpectedAnswersMeanNone() throws Exception {
        assertThat(parse("{}")).isFalse();
        assertThat(PasskeyLookup.containsPasskey(null)).isFalse();
    }
}
