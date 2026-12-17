package com.carle7.bpmonitor;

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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Through the real security filter chain: logged-out access is refused and one user can't reach another's data. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bpaccess;DB_CLOSE_DELAY=-1",
        "app.reminders.enabled=false"})
@AutoConfigureMockMvc
class ApiAccessControlTest {

    @Autowired MockMvc mvc;
    @Autowired AppUserRepository users;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean JavaMailSender sender;

    private static final String SCHEDULE = """
            {"startDate":"2026-12-17","endDate":"2026-12-23","readingsPerDay":2,"readingTimes":["08:00","17:00"],
             "remindersEnabled":false,"reminderMinutesBefore":5,"notes":null,"completed":false}""";

    @BeforeEach
    void setUp() {
        jdbc.execute("delete from reminder_log");
        jdbc.execute("delete from reading");
        jdbc.execute("delete from schedule");
        jdbc.execute("delete from auth_token");
        jdbc.execute("delete from app_user");
        for (String email : new String[]{"alice@example.com", "bob@example.com"}) {
            AppUser u = new AppUser(email, email.startsWith("alice") ? "Alice Secret" : "Bob Other",
                    LocalDate.of(1960, 5, 1), Gender.FEMALE, "Europe/London", "x");
            u.setActive(true);
            users.save(u);
        }
    }

    private long aliceCreatesSchedule() throws Exception {
        MvcResult r = mvc.perform(post("/api/schedules").with(user("alice@example.com")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(SCHEDULE))
                .andExpect(status().isCreated()).andReturn();
        String body = r.getResponse().getContentAsString();
        return Long.parseLong(body.replaceAll("(?s).*\"id\":(\\d+).*", "$1"));
    }

    @Test
    void loggedOutRequestsAreRefused() throws Exception {
        mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/schedules")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/schedules/1/grid")).andExpect(status().isUnauthorized());
    }

    @Test
    void meReturnsOnlyTheCallersOwnDetails() throws Exception {
        mvc.perform(get("/api/me").with(user("bob@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("bob@example.com"));
    }

    @Test
    void anotherUsersScheduleIsNotFoundForEveryOperation() throws Exception {
        long id = aliceCreatesSchedule();
        var bob = user("bob@example.com");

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
        mvc.perform(get("/api/schedules/" + id + "/grid").with(user("alice@example.com"))).andExpect(status().isOk());
    }

    @Test
    void forgotPasswordGivesTheSameAnswerForKnownAndUnknownAddresses() throws Exception {
        String known = mvc.perform(post("/api/auth/forgot-password").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"alice@example.com\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String unknown = mvc.perform(post("/api/auth/forgot-password").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"nobody@example.com\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(known.replace("alice@example.com", "X")).isEqualTo(unknown.replace("nobody@example.com", "X"));
    }
}
