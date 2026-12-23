package com.carle7.bpmonitor.demo;

import com.carle7.bpmonitor.auth.api.ApiException;
import com.carle7.bpmonitor.reading.ReadingRepository;
import com.carle7.bpmonitor.reminder.ReminderService;
import com.carle7.bpmonitor.results.ResultsMailService;
import com.carle7.bpmonitor.schedule.Schedule;
import com.carle7.bpmonitor.schedule.ScheduleRepository;
import com.carle7.bpmonitor.user.AppUser;
import com.carle7.bpmonitor.user.AppUserRepository;
import com.carle7.bpmonitor.user.Gender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

@SpringBootTest(properties = {"spring.datasource.url=jdbc:h2:mem:demotest;DB_CLOSE_DELAY=-1", "app.reminders.enabled=false"})
@Import(DemoTest.FixedClock.class)
class DemoTest {

    /** "Now" is Thu 17 Dec 2026, 10:00 UTC (= London): the 08:00 readings are due, the 20:00 ones are not. */
    static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(NOW, ZoneId.of("UTC"));
        }
    }

    @Autowired DemoService demo;
    @Autowired ReminderService reminders;
    @Autowired ResultsMailService results;
    @Autowired AppUserRepository users;
    @Autowired ScheduleRepository schedules;
    @Autowired ReadingRepository readings;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean JavaMailSender sender;

    @BeforeEach
    void clean() {
        jdbc.execute("delete from reminder_log");
        jdbc.execute("delete from reading");
        jdbc.execute("delete from schedule");
        jdbc.execute("delete from app_user");
    }

    private AppUser demoUser() {
        return users.findByEmail("demo@carle7.com").orElseThrow();
    }

    @Test
    void restoringBuildsAProfileAndTwoSchedulesRelativeToToday() {
        assertThat(demo.needsData()).isTrue();
        demo.restore();
        assertThat(demo.needsData()).isFalse();
        AppUser user = demoUser();
        assertThat(user.getExternalId()).isNull();   // linked to the identity provider on first login
        List<Schedule> list = schedules.findByUserIdOrderByStartDateAscIdAsc(user.getId());
        assertThat(list).hasSize(2);
        Schedule baseline = list.get(0);
        Schedule current = list.get(1);
        LocalDate today = LocalDate.of(2026, 12, 17);
        assertThat(baseline.isCompleted()).isTrue();
        assertThat(baseline.getEndDate()).isEqualTo(today.minusDays(21));
        assertThat(readings.countByScheduleId(baseline.getId())).isEqualTo(14);   // 7 days x 2, all entered
        assertThat(current.isCompleted()).isFalse();
        assertThat(current.getStartDate()).isEqualTo(today.minusDays(6));
        assertThat(current.getEndDate()).isEqualTo(today.plusDays(7));
        // 6 past days x 2, today's 08:00, minus the one missed evening reading
        assertThat(readings.countByScheduleId(current.getId())).isEqualTo(6 * 2 + 1 - 1);
        assertThat(list).allMatch(s -> !s.isRemindersEnabled());
        assertThat(jdbc.queryForObject("select count(*) from reading where systolic <= diastolic", Integer.class)).isZero();
    }

    @Test
    void restoringAgainThrowsAwayWhatTheVisitorDid() {
        demo.restore();
        AppUser user = demoUser();
        jdbc.update("update app_user set full_name = 'Somebody Else', time_zone = 'Asia/Tokyo' where id = ?", user.getId());
        jdbc.update("delete from reading");
        jdbc.update("update schedule set reminders_enabled = true, completed = true");
        demo.restore();
        AppUser after = demoUser();
        assertThat(after.getId()).isEqualTo(user.getId());
        assertThat(after.getFullName()).isEqualTo("Demo Account");
        assertThat(after.getTimeZone()).isEqualTo("Europe/London");
        assertThat(schedules.findByUserIdOrderByStartDateAscIdAsc(after.getId())).hasSize(2)
                .allMatch(s -> !s.isRemindersEnabled());
        assertThat(jdbc.queryForObject("select count(*) from reading", Integer.class)).isEqualTo(14 + 12);
        assertThat(jdbc.queryForObject("select count(*) from schedule", Integer.class)).isEqualTo(2);
    }

    @Test
    void anExistingLinkedDemoUserKeepsItsLink() {
        users.save(new AppUser("sub-demo", "demo@carle7.com", "Old Name", LocalDate.of(1990, 1, 1), Gender.FEMALE, "Europe/Paris"));
        demo.restore();
        assertThat(demoUser().getExternalId()).isEqualTo("sub-demo");
        assertThat(demoUser().getFullName()).isEqualTo("Demo Account");
    }

    @Test
    void theDemoAccountNeverGetsReminderEmailsEvenIfItTurnsThemOn() {
        demo.restore();
        // the current schedule has its 20:00 reading due soon; turn reminders on and look just before it
        jdbc.update("update schedule set reminders_enabled = true, reminder_minutes_before = 60");
        int sent = reminders.sendDueReminders(Instant.parse("2026-12-17T19:30:00Z"));
        assertThat(sent).isZero();
        verifyNoInteractions(sender);
    }

    @Test
    void anOrdinaryUserStillGetsReminders() {
        AppUser pat = users.save(new AppUser("sub-pat", "pat@example.com", "Pat Example", LocalDate.of(1960, 5, 1),
                Gender.FEMALE, "Europe/London"));
        Schedule s = new Schedule(pat, "tok");
        s.setStartDate(LocalDate.of(2026, 12, 14));
        s.setEndDate(LocalDate.of(2026, 12, 20));
        s.setReadingsPerDay(1);
        s.setTimes(List.of(java.time.LocalTime.of(20, 0)));
        s.setRemindersEnabled(true);
        s.setReminderMinutesBefore(60);
        schedules.save(s);
        org.mockito.Mockito.when(sender.createMimeMessage()).thenAnswer(i ->
                new jakarta.mail.internet.MimeMessage(jakarta.mail.Session.getInstance(new java.util.Properties())));
        assertThat(reminders.sendDueReminders(Instant.parse("2026-12-17T19:30:00Z"))).isEqualTo(1);
    }

    @Test
    void theDemoAccountCannotEmailResults() {
        demo.restore();
        AppUser user = demoUser();
        user.setExternalId("sub-demo");
        users.save(user);
        Long completed = schedules.findByUserIdOrderByStartDateAscIdAsc(user.getId()).get(0).getId();
        assertThatThrownBy(() -> results.emailResults("sub-demo", completed, List.of("me@example.com")))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getMessage()).contains("Demo account"));
        verifyNoInteractions(sender);
    }
}
