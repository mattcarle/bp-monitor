package com.carle7.bpmonitor;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import com.carle7.bpmonitor.auth.api.ApiException;
import com.carle7.bpmonitor.reading.ReadingRepository;
import com.carle7.bpmonitor.reminder.ReminderService;
import com.carle7.bpmonitor.schedule.ScheduleDtos.ReadingRequest;
import com.carle7.bpmonitor.schedule.ScheduleDtos.ScheduleDto;
import com.carle7.bpmonitor.schedule.ScheduleDtos.ScheduleRequest;
import com.carle7.bpmonitor.schedule.ScheduleService;
import com.carle7.bpmonitor.user.AppUser;
import com.carle7.bpmonitor.user.AppUserRepository;
import com.carle7.bpmonitor.user.Gender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bptest;DB_CLOSE_DELAY=-1",
        "app.reminders.enabled=false"})
@Import(BpMonitorServiceTest.FixedClock.class)
class BpMonitorServiceTest {

    /** "Now" is Thu 17 Dec 2026, 10:00 UTC (= London). */
    static final Instant NOW = Instant.parse("2026-12-17T10:00:00Z");

    @TestConfiguration
    static class FixedClock {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(NOW, ZoneId.of("UTC"));
        }
    }

    @Autowired ScheduleService service;
    @Autowired ReminderService reminders;
    @Autowired AppUserRepository users;
    @Autowired ReadingRepository readings;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean JavaMailSender sender;

    private String username;

    @BeforeEach
    void setUp() {
        jdbc.execute("delete from reminder_log");
        jdbc.execute("delete from reading");
        jdbc.execute("delete from schedule");
        jdbc.execute("delete from auth_token");
        jdbc.execute("delete from app_user");
        AppUser u = new AppUser("pat@example.com", "Pat Example", LocalDate.of(1960, 5, 1), Gender.FEMALE,
                "Europe/London", "x");
        u.setActive(true);
        username = users.save(u).getUsername();
        when(sender.createMimeMessage()).thenAnswer(i -> new MimeMessage(Session.getInstance(new Properties())));
    }

    private ScheduleRequest request(String start, String end, String... times) {
        return new ScheduleRequest(LocalDate.parse(start), LocalDate.parse(end), times.length, List.of(times),
                true, 5, null, false);
    }

    private ScheduleDto create(String start, String end) {
        return service.create(username, request(start, end, "08:00", "17:00"));
    }

    @Test
    void createsScheduleWithAutoName() {
        ScheduleDto dto = create("2026-12-17", "2026-12-23");
        assertThat(dto.name()).isEqualTo("Thu 17 Dec to Wed 23 Dec");
        assertThat(dto.readingTimes()).containsExactly("08:00", "17:00");
        assertThat(dto.hasReadings()).isFalse();
    }

    @Test
    void rejectsEndBeforeStart() {
        assertThatThrownBy(() -> create("2026-12-17", "2026-12-16"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.fieldErrors()).containsKey("endDate"));
    }

    @Test
    void rejectsOverlappingSchedulesButAllowsAdjacentOnes() {
        create("2026-12-14", "2026-12-20");
        assertThatThrownBy(() -> create("2026-12-20", "2026-12-26"))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getMessage()).contains("overlap"));
        assertThatThrownBy(() -> create("2026-12-10", "2026-12-14")).isInstanceOf(ApiException.class);
        assertThat(create("2026-12-21", "2026-12-27")).isNotNull();
    }

    @Test
    void rejectsUnorderedTimes() {
        assertThatThrownBy(() -> service.create(username, request("2026-12-17", "2026-12-23", "17:00", "08:00")))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.fieldErrors()).containsKey("readingTimes"));
    }

    @Test
    void rejectsTimesNotOnTheQuarterHour() {
        assertThatThrownBy(() -> service.create(username, request("2026-12-17", "2026-12-23", "08:10", "20:00")))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.fieldErrors().get("readingTimes")).contains("quarter hour"));
        assertThat(service.create(username, request("2026-12-17", "2026-12-23", "08:15", "20:45"))).isNotNull();
    }

    @Test
    void cannotEditDatesToExcludeExistingReadings() {
        ScheduleDto s = create("2026-12-17", "2026-12-23");
        service.saveReading(username, s.id(), new ReadingRequest(LocalDate.parse("2026-12-17"), 0, 130, 80));

        assertThatThrownBy(() -> service.update(username, s.id(), request("2026-12-18", "2026-12-23", "08:00", "17:00")))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getMessage()).contains("outside"));
        // widening, or shrinking while keeping the reading, is fine
        assertThat(service.update(username, s.id(), request("2026-12-15", "2026-12-25", "08:00", "17:00")).startDate())
                .isEqualTo(LocalDate.parse("2026-12-15"));
        assertThat(service.update(username, s.id(), request("2026-12-17", "2026-12-17", "08:00", "17:00")).name())
                .isEqualTo("Thu 17 Dec to Thu 17 Dec");
    }

    @Test
    void cannotEditTimesOnceReadingsExistButCanEditRemindersAndNotes() {
        ScheduleDto s = create("2026-12-17", "2026-12-23");
        service.update(username, s.id(), request("2026-12-17", "2026-12-23", "07:00", "19:00")); // no readings yet: ok
        service.saveReading(username, s.id(), new ReadingRequest(LocalDate.parse("2026-12-17"), 0, 130, 80));

        assertThatThrownBy(() -> service.update(username, s.id(), request("2026-12-17", "2026-12-23", "08:00", "19:00")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.update(username, s.id(), request("2026-12-17", "2026-12-23", "07:00")))
                .isInstanceOf(ApiException.class);

        ScheduleDto edited = service.update(username, s.id(), new ScheduleRequest(LocalDate.parse("2026-12-17"),
                LocalDate.parse("2026-12-23"), 2, List.of("07:00", "19:00"), false, 30, "After coffee", true));
        assertThat(edited.remindersEnabled()).isFalse();
        assertThat(edited.reminderMinutesBefore()).isEqualTo(30);
        assertThat(edited.notes()).isEqualTo("After coffee");
        assertThat(edited.completed()).isTrue();
    }

    @Test
    void validatesAndUpsertsReadings() {
        ScheduleDto s = create("2026-12-17", "2026-12-23");
        LocalDate day = LocalDate.parse("2026-12-17");
        assertThatThrownBy(() -> service.saveReading(username, s.id(), new ReadingRequest(day, 0, 80, 120)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.saveReading(username, s.id(), new ReadingRequest(day, 2, 120, 80)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.saveReading(username, s.id(), new ReadingRequest(day.plusDays(30), 0, 120, 80)))
                .isInstanceOf(ApiException.class);

        service.saveReading(username, s.id(), new ReadingRequest(day, 0, 120, 80));
        service.saveReading(username, s.id(), new ReadingRequest(day, 0, 125, 82));
        assertThat(readings.countByScheduleId(s.id())).isEqualTo(1);
        var grid = service.grid(username, s.id());
        assertThat(grid.rows().get(0).cells().get(0).systolic()).isEqualTo(125);
        assertThat(grid.summary().readings()).isEqualTo(1);

        service.deleteReading(username, s.id(), day, 0);
        assertThat(readings.countByScheduleId(s.id())).isZero();
    }

    @Test
    void futureReadingsAreRejectedExceptUpToSixHoursEarly() {
        // now is Thu 17 Dec 10:00
        ScheduleDto s = service.create(username, request("2026-12-17", "2026-12-18", "11:00", "20:00"));
        LocalDate today = LocalDate.parse("2026-12-17");
        service.saveReading(username, s.id(), new ReadingRequest(today, 0, 120, 80)); // due 11:00: within 6 hours
        assertThatThrownBy(() -> service.saveReading(username, s.id(), new ReadingRequest(today, 1, 120, 80))) // due 20:00
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getMessage()).contains("14:00 on Thu 17-Dec-26"));
        assertThatThrownBy(() -> service.saveReading(username, s.id(), new ReadingRequest(today.plusDays(1), 0, 120, 80)))
                .isInstanceOf(ApiException.class);
        assertThat(readings.countByScheduleId(s.id())).isEqualTo(1);
    }

    @Test
    void earlyEntryIsNotAllowedBeforeThePreviousReadingsScheduledTime() {
        // 14:00 is due in 4 hours (so within 6), but the previous reading is scheduled for 12:00, which hasn't happened yet
        ScheduleDto s = service.create(username, request("2026-12-17", "2026-12-17", "09:00", "12:00", "14:00"));
        LocalDate today = LocalDate.parse("2026-12-17");
        assertThatThrownBy(() -> service.saveReading(username, s.id(), new ReadingRequest(today, 2, 120, 80)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getMessage()).contains("12:00 on Thu 17-Dec-26"));
        service.saveReading(username, s.id(), new ReadingRequest(today, 1, 120, 80)); // 12:00: earliest is 09:00
    }

    @Test
    void completedScheduleIsReadOnlyUntilReopened() {
        ScheduleDto s = create("2026-12-17", "2026-12-23");
        LocalDate day = LocalDate.parse("2026-12-17");
        service.saveReading(username, s.id(), new ReadingRequest(day, 0, 120, 80));
        ScheduleRequest done = new ScheduleRequest(s.startDate(), s.endDate(), 2, s.readingTimes(), true, 5, null, true);
        assertThat(service.update(username, s.id(), done).completed()).isTrue();

        assertThatThrownBy(() -> service.saveReading(username, s.id(), new ReadingRequest(day, 0, 125, 82))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.deleteReading(username, s.id(), day, 0)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.update(username, s.id(), new ScheduleRequest(s.startDate(), s.endDate(), 2, s.readingTimes(), true, 5, "new note", true)))
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getMessage()).contains("Untick"));
        assertThatThrownBy(() -> service.update(username, s.id(), new ScheduleRequest(s.startDate(), s.endDate(), 2, s.readingTimes(), true, 5, null, false)
                .withNotes("sneaky"))).isInstanceOf(ApiException.class);

        // reopening (only the flag changes) works, then edits are possible again
        assertThat(service.update(username, s.id(), new ScheduleRequest(s.startDate(), s.endDate(), 2, s.readingTimes(), true, 5, null, false)).completed()).isFalse();
        service.saveReading(username, s.id(), new ReadingRequest(day, 0, 125, 82));
    }

    @Test
    void deletingScheduleRemovesItsReadings() {
        ScheduleDto s = create("2026-12-17", "2026-12-23");
        service.saveReading(username, s.id(), new ReadingRequest(LocalDate.parse("2026-12-17"), 0, 120, 80));
        service.delete(username, s.id());
        assertThat(service.list(username)).isEmpty();
        assertThat(readings.count()).isZero();
    }

    @Test
    void remindersAreSentOnceInTheWindowBeforeTheReading() {
        create("2026-12-17", "2026-12-23"); // 08:00 and 17:00, 5 minutes before
        // 16:54: 17:00 reminder not due yet (16:55)
        assertThat(reminders.sendDueReminders(Instant.parse("2026-12-17T16:54:00Z"))).isZero();
        assertThat(reminders.sendDueReminders(Instant.parse("2026-12-17T16:55:00Z"))).isEqualTo(1);
        // not repeated, and not after the reading was due
        assertThat(reminders.sendDueReminders(Instant.parse("2026-12-17T16:58:00Z"))).isZero();
        assertThat(reminders.sendDueReminders(Instant.parse("2026-12-17T17:00:00Z"))).isZero();
        verify(sender, times(1)).send(any(MimeMessage.class));
    }

    @Test
    void noReminderWhenReadingAlreadyEnteredOrRemindersOff() {
        ScheduleDto s = create("2026-12-17", "2026-12-23");
        jdbc.update("insert into reading (schedule_id, reading_date, slot_index, systolic, diastolic, entered_at) values (?, ?, 0, 120, 80, now())", s.id(), LocalDate.parse("2026-12-18"));
        assertThat(reminders.sendDueReminders(Instant.parse("2026-12-18T07:56:00Z"))).isZero();

        service.update(username, s.id(), new ScheduleRequest(s.startDate(), s.endDate(), 2, s.readingTimes(), false, 5, null, false));
        assertThat(reminders.sendDueReminders(Instant.parse("2026-12-18T16:56:00Z"))).isZero();
        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void reminderLinkTurnsRemindersOff() {
        create("2026-12-17", "2026-12-23");
        String token = jdbc.queryForObject("select reminder_token from schedule", String.class);
        assertThat(service.turnRemindersOff(token)).isEqualTo("Thu 17 Dec to Wed 23 Dec");
        assertThat(service.list(username).get(0).remindersEnabled()).isFalse();
        assertThatThrownBy(() -> service.turnRemindersOff("nope")).isInstanceOf(ApiException.class);
    }

    @Test
    void otherUsersCannotSeeASchedule() {
        ScheduleDto s = create("2026-12-17", "2026-12-23");
        AppUser other = new AppUser("sam@example.com", "Sam", LocalDate.of(1970, 1, 1), Gender.MALE, "Europe/London", "x");
        other.setActive(true);
        users.save(other);
        assertThatThrownBy(() -> service.grid("sam@example.com", s.id())).isInstanceOf(ApiException.class);
        assertThat(service.list("sam@example.com")).isEmpty();
    }
}
