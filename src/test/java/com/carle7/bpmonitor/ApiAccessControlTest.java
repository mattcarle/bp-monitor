package com.carle7.bpmonitor;

import com.carle7.bpmonitor.auth.ReturnTo;
import com.carle7.bpmonitor.user.AppUser;
import com.carle7.bpmonitor.user.AppUserRepository;
import com.carle7.bpmonitor.user.Gender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Through the real security filter chain: logged-out access is refused, one user can't reach another's data, and the
 * login/profile flow around the shared identity provider behaves.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bpaccess;DB_CLOSE_DELAY=-1",
        "app.reminders.enabled=false",
        "app.base-url=https://example.test/bp-monitor",
        "app.oidc.issuer=https://idp.example.test/realms/carle7"})
@AutoConfigureMockMvc
class ApiAccessControlTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean JavaMailSender sender;

    private static final String SCHEDULE = """
            {"startDate":"2026-12-17","endDate":"2026-12-23","readingsPerDay":2,"readingTimes":["08:00","17:00"],
             "remindersEnabled":false,"reminderMinutesBefore":5,"notes":null,"completed":false}""";
    private static final String PROFILE = """
            {"fullName":"Newcomer","dateOfBirth":"1980-02-03","gender":"MALE","timeZone":"Europe/London"}""";

    @BeforeEach
    void setUp() {
        jdbc.execute("delete from reminder_log");
        jdbc.execute("delete from reading");
        jdbc.execute("delete from schedule");
        jdbc.execute("delete from app_user");
        users.save(new AppUser("sub-alice", "alice@example.com", "Alice Secret", LocalDate.of(1960, 5, 1),
                Gender.FEMALE, "Europe/London"));
        users.save(new AppUser("sub-bob", "bob@example.com", "Bob Other", LocalDate.of(1960, 5, 1),
                Gender.FEMALE, "Europe/London"));
    }

    private static RequestPostProcessor identity(String subject, String email, boolean verified) {
        return oidcLogin().idToken(t -> t.subject(subject).claim("email", email).claim("email_verified", verified)
                .claim("name", "Some Body"));
    }

    private long aliceCreatesSchedule() throws Exception {
        MvcResult r = mvc.perform(post("/api/schedules").with(user("sub-alice")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(SCHEDULE))
                .andExpect(status().isCreated()).andReturn();
        String body = r.getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll("(?s).*\"id\":(\\d+).*", "$1"));
    }

    // ---- access control -------------------------------------------------------------------------------------

    @Test
    void loggedOutRequestsAreRefused() throws Exception {
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/schedules")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/schedules/1/grid")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/me/profile").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(PROFILE))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void meReturnsOnlyTheCallersOwnDetails() throws Exception {
        mvc.perform(get("/api/me").with(user("sub-bob")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("bob@example.com"));
    }

    @Test
    void anotherUsersScheduleIsNotFoundForEveryOperation() throws Exception {
        long id = aliceCreatesSchedule();
        var bob = user("sub-bob");

        mvc.perform(get("/api/schedules/" + id + "/grid").with(bob)).andExpect(status().isNotFound());
        mvc.perform(put("/api/schedules/" + id).with(bob).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(SCHEDULE)).andExpect(status().isNotFound());
        mvc.perform(put("/api/schedules/" + id + "/readings").with(bob).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"date\":\"2026-12-17\",\"slot\":0,\"systolic\":130,\"diastolic\":80}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/schedules/" + id + "/readings").with(bob).with(csrf())
                .param("date", "2026-12-17").param("slot", "0")).andExpect(status().isNotFound());
        mvc.perform(post("/api/schedules/" + id + "/email-results").with(bob).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"recipients\":[\"x@example.com\"]}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/schedules/" + id).with(bob).with(csrf())).andExpect(status().isNotFound());

        // Bob's list never includes it, and it is still intact for Alice.
        mvc.perform(get("/api/schedules").with(bob)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/schedules/" + id + "/grid").with(user("sub-alice"))).andExpect(status().isOk());
    }

    @Test
    void anAccountWithoutAProfileCannotUseTheData() throws Exception {
        // Logged in at the identity provider, but no profile here yet: no data, and nothing of anyone else's.
        var newcomer = identity("sub-new", "new@example.com", true);
        mvc.perform(get("/api/schedules").with(newcomer)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").with(newcomer)).andExpect(status().isNotFound());
    }

    // ---- status and first-time profile ----------------------------------------------------------------------

    @Test
    void statusWhenLoggedOutHasNoUser() throws Exception {
        mvc.perform(get("/api/auth/status")).andExpect(status().isOk())
                .andExpect(jsonPath("$.user").doesNotExist())
                .andExpect(jsonPath("$.pendingProfile").doesNotExist())
                .andExpect(jsonPath("$.hasPasskey").value(false));
    }

    @Test
    void statusShowsAProfileOrThePendingIdentity() throws Exception {
        mvc.perform(get("/api/auth/status").with(identity("sub-alice", "alice@example.com", true)))
                .andExpect(jsonPath("$.user.fullName").value("Alice Secret"))
                .andExpect(jsonPath("$.pendingProfile").doesNotExist());
        mvc.perform(get("/api/auth/status").with(identity("sub-new", "new@example.com", true)))
                .andExpect(jsonPath("$.user").doesNotExist())
                .andExpect(jsonPath("$.pendingProfile.email").value("new@example.com"));
    }

    @Test
    void firstTimeProfileIsCreatedFromTheVerifiedIdentity() throws Exception {
        var newcomer = identity("sub-new", "New@Example.com", true);
        mvc.perform(post("/api/me/profile").with(newcomer).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(PROFILE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("New@Example.com"))
                .andExpect(jsonPath("$.fullName").value("Newcomer"));

        AppUser saved = users.findByExternalId("sub-new").orElseThrow();
        assertThat(saved.isActive()).isTrue();
        assertThat(saved.getUsername()).isEqualTo("new@example.com");
        mvc.perform(get("/api/schedules").with(user("sub-new"))).andExpect(status().isOk());

        // A second attempt is refused rather than overwriting the first.
        mvc.perform(post("/api/me/profile").with(newcomer).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(PROFILE))
                .andExpect(status().isConflict());
    }

    @Test
    void profileNeedsAVerifiedEmailAndAFreeAddress() throws Exception {
        mvc.perform(post("/api/me/profile").with(identity("sub-x", "x@example.com", false)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(PROFILE))
                .andExpect(status().isForbidden());
        // Someone else's profile already uses this address: it must not be taken over.
        mvc.perform(post("/api/me/profile").with(identity("sub-evil", "alice@example.com", true)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(PROFILE))
                .andExpect(status().isConflict());
        assertThat(users.findByExternalId("sub-evil")).isEmpty();
        assertThat(users.findByExternalId("sub-alice")).isPresent();
    }

    @Test
    void profileDetailsAreValidated() throws Exception {
        mvc.perform(post("/api/me/profile").with(identity("sub-new", "new@example.com", true)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"\",\"dateOfBirth\":\"2999-01-01\",\"gender\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.fullName").exists())
                .andExpect(jsonPath("$.fieldErrors.dateOfBirth").exists())
                .andExpect(jsonPath("$.fieldErrors.gender").exists());
    }

    // ---- login redirects ------------------------------------------------------------------------------------

    @Test
    void loginRemembersASafeReturnPathAndHeadsForTheAppsOwnAuthorizationEndpoint() throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(get("/api/auth/login").param("returnTo", "/?schedule=3&date=2026-12-17&slot=1").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(r -> assertThat(r.getResponse().getRedirectedUrl())
                        .isEqualTo("https://example.test/bp-monitor/api/auth/oauth2/authorization/keycloak"));
        assertThat(session.getAttribute(ReturnTo.ATTRIBUTE)).isEqualTo("/?schedule=3&date=2026-12-17&slot=1");
    }

    @Test
    void loginIgnoresReturnPathsThatCouldLeaveTheApp() throws Exception {
        for (String bad : new String[]{"//evil.example", "https://evil.example/", "/\\evil.example", "evil", "/a\nb"}) {
            MockHttpSession session = new MockHttpSession();
            mvc.perform(get("/api/auth/login").param("returnTo", bad).session(session))
                    .andExpect(status().is3xxRedirection());
            assertThat(session.getAttribute(ReturnTo.ATTRIBUTE)).as(bad).isNull();
        }
    }

    @Test
    void theAuthorizationRequestUsesPkceAndTheAppsPublicCallback() throws Exception {
        MvcResult r = mvc.perform(get("/api/auth/oauth2/authorization/keycloak")).andExpect(status().is3xxRedirection())
                .andReturn();
        String url = r.getResponse().getRedirectedUrl();
        assertThat(url).startsWith("https://idp.example.test/realms/carle7/protocol/openid-connect/auth?")
                .contains("response_type=code", "client_id=bp-monitor", "code_challenge_method=S256", "code_challenge=",
                        "redirect_uri=https://example.test/bp-monitor/api/auth/oauth2/callback/keycloak")
                .doesNotContain("registrations");
    }

    @Test
    void registerOpensTheIdentityProvidersRegistrationForm() throws Exception {
        MvcResult r = mvc.perform(get("/api/auth/oauth2/authorization/keycloak").param("register", "1"))
                .andExpect(status().is3xxRedirection()).andReturn();
        assertThat(r.getResponse().getRedirectedUrl())
                .startsWith("https://idp.example.test/realms/carle7/protocol/openid-connect/registrations?")
                .contains("response_type=code", "client_id=bp-monitor", "code_challenge_method=S256");
    }

    @Test
    void swaggerAndApiDocsAreNotServedUnlessSwitchedOn() throws Exception {
        // SWAGGER=true is set only by dev-backend.sh; by default these paths fall under the normal login rule
        mvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
        mvc.perform(get("/swagger-ui.html")).andExpect(status().isUnauthorized());
        mvc.perform(get("/h2-console/")).andExpect(status().isUnauthorized());
    }

    @Test
    void passkeySetupAsksTheIdentityProviderToRegisterOne() throws Exception {
        MvcResult start = mvc.perform(get("/api/auth/login").param("passkey", "1")).andExpect(status().is3xxRedirection()).andReturn();
        assertThat(start.getResponse().getRedirectedUrl()).endsWith("/api/auth/oauth2/authorization/keycloak?passkey=1");
        MvcResult r = mvc.perform(get("/api/auth/oauth2/authorization/keycloak").param("passkey", "1"))
                .andExpect(status().is3xxRedirection()).andReturn();
        assertThat(r.getResponse().getRedirectedUrl())
                .startsWith("https://idp.example.test/realms/carle7/protocol/openid-connect/auth?")
                .contains("kc_action=webauthn-register-passwordless", "code_challenge_method=S256", "client_id=bp-monitor");
        // an ordinary login carries no such request
        assertThat(mvc.perform(get("/api/auth/oauth2/authorization/keycloak")).andReturn().getResponse().getRedirectedUrl())
                .doesNotContain("kc_action");
    }

    @Test
    void logoutEndsTheIdentityProvidersSessionToo() throws Exception {
        mvc.perform(post("/api/auth/logout").with(identity("sub-alice", "alice@example.com", true)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(r -> assertThat(r.getResponse().getContentAsString())
                        .contains("https://idp.example.test/realms/carle7/protocol/openid-connect/logout?id_token_hint=")
                        .contains("post_logout_redirect_uri=https%3A%2F%2Fexample.test%2Fbp-monitor%2Flogin"));
    }
}
