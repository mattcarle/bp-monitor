package com.carle7.bpmonitor;

import com.carle7.bpmonitor.auth.IdentityService;
import com.carle7.bpmonitor.user.AppUser;
import com.carle7.bpmonitor.user.AppUserRepository;
import com.carle7.bpmonitor.user.Gender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** How a login at the shared identity provider is matched to this app's own users. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bpidentity;DB_CLOSE_DELAY=-1",
        "app.reminders.enabled=false"})
class IdentityServiceTest {

    @Autowired IdentityService identities;
    @Autowired AppUserRepository users;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean JavaMailSender sender;

    @BeforeEach
    void setUp() {
        jdbc.execute("delete from reminder_log");
        jdbc.execute("delete from reading");
        jdbc.execute("delete from schedule");
        jdbc.execute("delete from app_user");
    }

    /** A user from before the shared login existed: no link to an identity yet. */
    private AppUser legacyUser(String email) {
        AppUser u = new AppUser(null, email, "Pat Example", LocalDate.of(1960, 5, 1), Gender.FEMALE, "Europe/London");
        return users.save(u);
    }

    @Test
    void anExistingLocalUserIsLinkedByVerifiedEmailOnFirstLogin() {
        legacyUser("pat@example.com");
        assertThat(identities.resolve("sub-1", "Pat@Example.com", true)).isPresent();
        assertThat(users.findByExternalId("sub-1")).isPresent();
    }

    @Test
    void anUnverifiedEmailNeverLinks() {
        legacyUser("pat@example.com");
        assertThat(identities.resolve("sub-evil", "pat@example.com", false)).isEmpty();
        assertThat(users.findByExternalId("sub-evil")).isEmpty();
    }

    @Test
    void aProfileAlreadyLinkedToSomeoneElseIsNotTakenOver() {
        legacyUser("pat@example.com");
        identities.resolve("sub-1", "pat@example.com", true);
        assertThat(identities.resolve("sub-2", "pat@example.com", true)).isEmpty();
        assertThat(users.findByExternalId("sub-1")).isPresent();
        assertThat(users.findByExternalId("sub-2")).isEmpty();
    }

    @Test
    void anUnknownIdentityHasNoProfileYet() {
        assertThat(identities.resolve("sub-new", "new@example.com", true)).isEmpty();
        assertThat(users.count()).isZero();
    }

    @Test
    void aVerifiedEmailChangeAtTheIdentityProviderIsFollowed() {
        users.save(new AppUser("sub-1", "old@example.com", "Pat", LocalDate.of(1960, 5, 1), Gender.FEMALE, "Europe/London"));
        assertThat(identities.resolve("sub-1", "new@example.com", true)).isPresent();
        AppUser u = users.findByExternalId("sub-1").orElseThrow();
        assertThat(u.getEmail()).isEqualTo("new@example.com");
        assertThat(u.getUsername()).isEqualTo("new@example.com");
    }

    @Test
    void anEmailChangeIsIgnoredIfItIsUnverifiedOrAlreadyUsed() {
        users.save(new AppUser("sub-1", "pat@example.com", "Pat", LocalDate.of(1960, 5, 1), Gender.FEMALE, "Europe/London"));
        users.save(new AppUser("sub-2", "sam@example.com", "Sam", LocalDate.of(1970, 1, 1), Gender.MALE, "Europe/London"));
        identities.resolve("sub-1", "other@example.com", false);
        identities.resolve("sub-1", "sam@example.com", true);
        assertThat(users.findByExternalId("sub-1").orElseThrow().getEmail()).isEqualTo("pat@example.com");
    }
}
