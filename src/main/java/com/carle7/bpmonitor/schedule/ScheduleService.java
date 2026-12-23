package com.carle7.bpmonitor.schedule;

import com.carle7.bpmonitor.auth.api.ApiException;
import com.carle7.bpmonitor.reading.Reading;
import com.carle7.bpmonitor.reading.ReadingGrid;
import com.carle7.bpmonitor.reading.ReadingRepository;
import com.carle7.bpmonitor.reminder.ReminderLogRepository;
import com.carle7.bpmonitor.schedule.ScheduleDtos.GridDto;
import com.carle7.bpmonitor.schedule.ScheduleDtos.ReadingRequest;
import com.carle7.bpmonitor.schedule.ScheduleDtos.ScheduleDto;
import com.carle7.bpmonitor.schedule.ScheduleDtos.ScheduleRequest;
import com.carle7.bpmonitor.user.AppUser;
import com.carle7.bpmonitor.user.AppUserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ScheduleService {

    static final Set<Integer> REMINDER_MINUTES = Set.of(5, 10, 15, 20, 30, 45, 60);
    static final int MAX_DAYS = 366;
    /** How long before its scheduled time a reading may be entered. */
    static final int EARLY_HOURS = 6;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ScheduleRepository schedules;
    private final ReadingRepository readings;
    private final ReminderLogRepository reminderLog;
    private final AppUserRepository users;
    private final Clock clock;

    public ScheduleService(ScheduleRepository schedules, ReadingRepository readings, ReminderLogRepository reminderLog,
                           AppUserRepository users, Clock clock) {
        this.schedules = schedules;
        this.readings = readings;
        this.reminderLog = reminderLog;
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ScheduleDto> list(String subject) {
        AppUser user = user(subject);
        return schedules.findByUserIdOrderByStartDateAscIdAsc(user.getId()).stream().map(s -> dto(s, user)).toList();
    }

    @Transactional
    public ScheduleDto create(String subject, ScheduleRequest request) {
        AppUser user = user(subject);
        Schedule schedule = new Schedule(user, newToken());
        List<LocalTime> times = validate(request, user, null);
        schedule.setStartDate(request.startDate());
        schedule.setEndDate(request.endDate());
        schedule.setReadingsPerDay(request.readingsPerDay());
        schedule.setTimes(times);
        applyEditable(schedule, request);
        return dto(schedules.save(schedule), user);
    }

    @Transactional
    public ScheduleDto update(String subject, Long id, ScheduleRequest request) {
        AppUser user = user(subject);
        Schedule schedule = owned(user, id);
        if (schedule.isCompleted() && changesAnythingButCompletion(schedule, request)) {
            throw new ApiException(HttpStatus.CONFLICT, LOCKED + " Untick \"Marked as Completed\" and save before making other changes.");
        }
        List<LocalTime> times = validate(request, user, schedule);

        boolean datesChanged = !request.startDate().equals(schedule.getStartDate())
                || !request.endDate().equals(schedule.getEndDate());
        if (datesChanged) {
            long outside = readings.countOutside(id, request.startDate(), request.endDate());
            if (outside > 0) {
                throw new ApiException(HttpStatus.CONFLICT, "The dates can't be changed to this range: "
                        + (outside == 1 ? "1 existing reading falls" : outside + " existing readings fall")
                        + " outside it.");
            }
        }
        boolean timesChanged = request.readingsPerDay() != schedule.getReadingsPerDay() || !times.equals(schedule.times());
        if (timesChanged && readings.countByScheduleId(id) > 0) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "The number of readings per day and the reading times can't be changed once readings have been entered.");
        }

        schedule.setStartDate(request.startDate());
        schedule.setEndDate(request.endDate());
        schedule.setReadingsPerDay(request.readingsPerDay());
        schedule.setTimes(times);
        applyEditable(schedule, request);
        return dto(schedule, user);
    }

    @Transactional
    public void delete(String subject, Long id) {
        Schedule schedule = owned(user(subject), id);
        readings.deleteBySchedule(id);
        reminderLog.deleteBySchedule(id);
        schedules.delete(schedule);
    }

    @Transactional(readOnly = true)
    public GridDto grid(String subject, Long id) {
        AppUser user = user(subject);
        Schedule schedule = owned(user, id);
        ReadingGrid.Grid grid = ReadingGrid.build(schedule, readings.findByScheduleId(id), user.zone(), Instant.now(clock));
        return new GridDto(dto(schedule, user), grid.times().stream().map(t -> t.format(Schedule.TIME)).toList(),
                grid.rows(), grid.averages(), grid.overall(), grid.summary());
    }

    @Transactional
    public void saveReading(String subject, Long id, ReadingRequest request) {
        AppUser user = user(subject);
        Schedule schedule = owned(user, id);
        requireNotCompleted(schedule);
        Map<String, String> errors = new LinkedHashMap<>();
        if (request.date().isBefore(schedule.getStartDate()) || request.date().isAfter(schedule.getEndDate())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "That date is outside the schedule.");
        }
        if (request.slot() < 0 || request.slot() >= schedule.getReadingsPerDay()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Unknown reading time.");
        }
        ZonedDateTime earliest = earliestEntry(schedule, request.date(), request.slot(), user.zone());
        if (Instant.now(clock).isBefore(earliest.toInstant())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "This reading can't be entered yet. You can enter it from "
                    + earliest.toLocalTime() + " on " + ScheduleNames.tableDate(earliest.toLocalDate()) + ".");
        }
        if (request.systolic() < 50 || request.systolic() > 300) {
            errors.put("systolic", "Systolic must be between 50 and 300");
        }
        if (request.diastolic() < 30 || request.diastolic() > 200) {
            errors.put("diastolic", "Diastolic must be between 30 and 200");
        }
        if (errors.isEmpty() && request.systolic() <= request.diastolic()) {
            errors.put("systolic", "Systolic must be higher than diastolic");
        }
        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please correct the highlighted fields.", errors);
        }
        Reading reading = readings.findByScheduleIdAndReadingDateAndSlotIndex(id, request.date(), request.slot())
                .orElseGet(() -> new Reading(schedule, request.date(), request.slot()));
        reading.set(request.systolic(), request.diastolic(), Instant.now(clock).truncatedTo(ChronoUnit.SECONDS));
        readings.save(reading);
    }

    @Transactional
    public void deleteReading(String subject, Long id, LocalDate date, int slot) {
        requireNotCompleted(owned(user(subject), id));
        readings.findByScheduleIdAndReadingDateAndSlotIndex(id, date, slot).ifPresent(readings::delete);
    }

    /**
     * The first moment a reading can be entered: {@value #EARLY_HOURS} hours before it is scheduled, but no earlier than
     * the scheduled time of the reading before it (the previous reading of the day, or the last one of the day before).
     */
    static ZonedDateTime earliestEntry(Schedule schedule, LocalDate date, int slot, ZoneId zone) {
        List<LocalTime> times = schedule.times();
        ZonedDateTime earliest = ReadingGrid.due(times, date, slot, zone).minusHours(EARLY_HOURS);
        ZonedDateTime previous = slot > 0 ? ReadingGrid.due(times, date, slot - 1, zone)
                : date.isAfter(schedule.getStartDate()) ? ReadingGrid.due(times, date.minusDays(1), times.size() - 1, zone) : null;
        return previous != null && previous.isAfter(earliest) ? previous : earliest;
    }

    /** Turns reminders off for the schedule the (secret) link's token belongs to; returns its name. */
    @Transactional
    public String turnRemindersOff(String token) {
        Schedule schedule = schedules.findByReminderToken(token == null ? "" : token)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "This link is not valid."));
        schedule.setRemindersEnabled(false);
        return schedule.name(LocalDate.now(clock.withZone(schedule.getUser().zone())));
    }

    // ---------------------------------------------------------------------------------------------------------

    private static final String LOCKED = "This schedule is marked as completed, so it can't be changed.";

    /** A completed schedule is read-only; only its "completed" flag can be changed (to reopen it). */
    private static void requireNotCompleted(Schedule schedule) {
        if (schedule.isCompleted()) {
            throw new ApiException(HttpStatus.CONFLICT, LOCKED + " Edit the schedule and untick \"Marked as Completed\" first.");
        }
    }

    private static boolean changesAnythingButCompletion(Schedule s, ScheduleRequest r) {
        String notes = r.notes() == null || r.notes().trim().isEmpty() ? null : r.notes().trim();
        Integer minutes = r.reminderMinutesBefore();
        return !r.startDate().equals(s.getStartDate()) || !r.endDate().equals(s.getEndDate())
                || r.readingsPerDay() != s.getReadingsPerDay()
                || !r.readingTimes().equals(s.times().stream().map(t -> t.format(Schedule.TIME)).toList())
                || r.remindersEnabled() != s.isRemindersEnabled()
                || (minutes != null && minutes != s.getReminderMinutesBefore())
                || !java.util.Objects.equals(notes, s.getNotes())
                || r.excludeExtremes() != s.isExcludeExtremes();
    }

    Schedule owned(AppUser user, Long id) {
        return schedules.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Schedule not found."));
    }

    private AppUser user(String subject) {
        return users.findByExternalId(subject).orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Not logged in."));
    }

    private void applyEditable(Schedule schedule, ScheduleRequest request) {
        schedule.setRemindersEnabled(request.remindersEnabled());
        Integer minutes = request.reminderMinutesBefore();
        schedule.setReminderMinutesBefore(minutes != null && REMINDER_MINUTES.contains(minutes) ? minutes : 5);
        String notes = request.notes() == null ? null : request.notes().trim();
        schedule.setNotes(notes == null || notes.isEmpty() ? null : notes);
        schedule.setCompleted(request.completed());
        schedule.setExcludeExtremes(request.excludeExtremes());
    }

    /** Checks the request's rules; returns the parsed reading times. {@code existing} is the schedule being edited. */
    private List<LocalTime> validate(ScheduleRequest request, AppUser user, Schedule existing) {
        Map<String, String> errors = new LinkedHashMap<>();
        LocalDate start = request.startDate();
        LocalDate end = request.endDate();
        boolean datesOk = false;

        if (end.isBefore(start)) {
            errors.put("endDate", "End date can't be before the start date");
        } else if (ChronoUnit.DAYS.between(start, end) + 1 > MAX_DAYS) {
            errors.put("endDate", "A schedule can be at most " + MAX_DAYS + " days long");
        } else {
            datesOk = true;
        }

        int n = request.readingsPerDay();
        if (n < 1 || n > 12) {
            errors.put("readingsPerDay", "Readings per day must be between 1 and 12");
        }
        List<LocalTime> times = new ArrayList<>();
        if (!errors.containsKey("readingsPerDay")) {
            if (request.readingTimes().size() != n) {
                errors.put("readingTimes", "Enter a time for each reading");
            } else {
                try {
                    for (String t : request.readingTimes()) {
                        times.add(LocalTime.parse(t, Schedule.TIME));
                    }
                    if (times.stream().anyMatch(t -> t.getMinute() % 15 != 0)) {
                        errors.put("readingTimes", "Reading times must be on the quarter hour (:00, :15, :30 or :45)");
                    }
                    for (int i = 1; i < times.size() && !errors.containsKey("readingTimes"); i++) {
                        if (!times.get(i).isAfter(times.get(i - 1))) {
                            errors.put("readingTimes", "Reading times must be in order, each later than the one before");
                            break;
                        }
                    }
                } catch (DateTimeException e) {
                    errors.put("readingTimes", "Enter every reading time as HH:MM");
                }
            }
        }

        if (request.remindersEnabled() && request.reminderMinutesBefore() != null
                && !REMINDER_MINUTES.contains(request.reminderMinutesBefore())) {
            errors.put("reminderMinutesBefore", "Choose how long before the reading to send the reminder");
        }
        if (!errors.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Please correct the highlighted fields.", errors);
        }

        if (datesOk) {
            Long excludeId = existing == null ? -1L : existing.getId();
            List<Schedule> clashes = schedules.findOverlapping(user.getId(), excludeId, start, end);
            if (!clashes.isEmpty()) {
                LocalDate today = LocalDate.now(clock.withZone(user.zone()));
                throw new ApiException(HttpStatus.CONFLICT, "These dates overlap the existing schedule "
                        + clashes.get(0).name(today) + ". Schedules can't overlap.");
            }
        }
        return times;
    }

    private ScheduleDto dto(Schedule s, AppUser user) {
        LocalDate today = LocalDate.now(clock.withZone(user.zone()));
        return new ScheduleDto(s.getId(), s.name(today), s.getStartDate(), s.getEndDate(), s.getReadingsPerDay(),
                s.times().stream().map(t -> t.format(Schedule.TIME)).toList(), s.isRemindersEnabled(),
                s.getReminderMinutesBefore(), s.getNotes(), s.isCompleted(), s.isExcludeExtremes(), s.getLastEmailedTo(), s.getLastEmailedAt(),
                readings.countByScheduleId(s.getId()) > 0);
    }

    private static String newToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
