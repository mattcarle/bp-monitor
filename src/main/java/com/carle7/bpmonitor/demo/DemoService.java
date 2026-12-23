package com.carle7.bpmonitor.demo;

import com.carle7.bpmonitor.reading.Reading;
import com.carle7.bpmonitor.reading.ReadingRepository;
import com.carle7.bpmonitor.reminder.ReminderLogRepository;
import com.carle7.bpmonitor.schedule.Schedule;
import com.carle7.bpmonitor.schedule.ScheduleRepository;
import com.carle7.bpmonitor.user.AppUser;
import com.carle7.bpmonitor.user.AppUserRepository;
import com.carle7.bpmonitor.user.Gender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Random;

/**
 * The data of the shared Demo account. Blood pressure readings are tied to dates, so rather than copying a fixed
 * template the Demo user's data is generated afresh relative to today: a completed baseline week a few weeks ago, and a
 * current two-week schedule with every reading that is already due filled in except one that was "missed". Whatever a
 * visitor changed is discarded each time this runs (every night, see {@link DemoScheduler}).
 */
@Service
public class DemoService {

    private static final Logger log = LoggerFactory.getLogger(DemoService.class);
    static final ZoneId LONDON = ZoneId.of("Europe/London");
    private static final List<LocalTime> TIMES = List.of(LocalTime.of(8, 0), LocalTime.of(20, 0));
    private static final SecureRandom RANDOM = new SecureRandom();

    private final AppUserRepository users;
    private final ScheduleRepository schedules;
    private final ReadingRepository readings;
    private final ReminderLogRepository reminderLog;
    private final DemoAccount account;
    private final Clock clock;

    public DemoService(AppUserRepository users, ScheduleRepository schedules, ReadingRepository readings,
                       ReminderLogRepository reminderLog, DemoAccount account, Clock clock) {
        this.users = users;
        this.schedules = schedules;
        this.readings = readings;
        this.reminderLog = reminderLog;
        this.account = account;
        this.clock = clock;
    }

    /** True if the Demo user has no profile or no schedules yet (never restored, or its data was removed). */
    @Transactional(readOnly = true)
    public boolean needsData() {
        return users.findByEmail(account.email())
                .map(u -> schedules.findByUserIdOrderByStartDateAscIdAsc(u.getId()).isEmpty()).orElse(true);
    }

    /** Replaces the Demo user's profile, schedules and readings with fresh demo data. */
    @Transactional
    public void restore() {
        AppUser demo = users.findByEmail(account.email()).orElseGet(() ->
                // not linked to the identity provider yet: that happens on its first login, by its verified email
                users.saveAndFlush(new AppUser(null, account.email(), "Demo Account", LocalDate.of(1962, 5, 14),
                        Gender.MALE, LONDON.getId())));
        demo.resetProfile("Demo Account", LocalDate.of(1962, 5, 14), Gender.MALE, LONDON.getId());
        for (Schedule s : schedules.findByUserIdOrderByStartDateAscIdAsc(demo.getId())) {
            readings.deleteBySchedule(s.getId());
            reminderLog.deleteBySchedule(s.getId());
            schedules.delete(s);
        }
        schedules.flush();

        ZonedDateTime now = ZonedDateTime.now(clock.withZone(LONDON));
        LocalDate today = now.toLocalDate();
        // a completed baseline week, a few weeks back: higher readings, every one entered
        Schedule baseline = schedule(demo, today.minusDays(27), today.minusDays(21), true,
                "Baseline week, before starting the new medication.");
        fill(baseline, now, 136, 86, null);
        // the current schedule: lower readings, those already due entered, one missed
        Schedule current = schedule(demo, today.minusDays(6), today.plusDays(7), false,
                "Two weeks of readings since starting the new medication.");
        fill(current, now, 126, 80, today.minusDays(3));
        log.info("Demo data restored: 2 schedules and {} readings", readings.count());
    }

    private Schedule schedule(AppUser user, LocalDate start, LocalDate end, boolean completed, String notes) {
        byte[] token = new byte[24];
        RANDOM.nextBytes(token);
        Schedule s = new Schedule(user, Base64.getUrlEncoder().withoutPadding().encodeToString(token));
        s.setStartDate(start);
        s.setEndDate(end);
        s.setReadingsPerDay(TIMES.size());
        s.setTimes(TIMES);
        s.setRemindersEnabled(false);   // no reminder emails for the Demo account, see ReminderService
        s.setReminderMinutesBefore(5);
        s.setNotes(notes);
        s.setCompleted(completed);
        return schedules.save(s);
    }

    /**
     * Enters the readings that are already due around the given averages (the morning one a little higher), with some
     * variation that is the same every time for a given date. {@code skipDate}'s evening reading is left out.
     */
    private void fill(Schedule schedule, ZonedDateTime now, int systolic, int diastolic, LocalDate skipDate) {
        for (LocalDate date = schedule.getStartDate(); !date.isAfter(schedule.getEndDate()); date = date.plusDays(1)) {
            for (int slot = 0; slot < TIMES.size(); slot++) {
                ZonedDateTime due = ZonedDateTime.of(date, TIMES.get(slot), LONDON);
                if (due.isAfter(now.minusMinutes(5))) continue;
                if (date.equals(skipDate) && slot == 1) continue;
                Random random = new Random(date.toEpochDay() * 31 + slot);
                int sys = systolic + (slot == 0 ? 4 : -3) + random.nextInt(13) - 6;
                int dia = diastolic + (slot == 0 ? 3 : -2) + random.nextInt(9) - 4;
                Reading r = new Reading(schedule, date, slot);
                r.set(sys, dia, due.plusMinutes(3 + random.nextInt(20)).toInstant());
                readings.save(r);
            }
        }
    }
}
