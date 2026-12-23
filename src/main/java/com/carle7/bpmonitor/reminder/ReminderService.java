package com.carle7.bpmonitor.reminder;

import com.carle7.bpmonitor.demo.DemoAccount;
import jakarta.mail.MessagingException;
import com.carle7.bpmonitor.config.AppProperties;
import com.carle7.bpmonitor.reading.ReadingGrid;
import com.carle7.bpmonitor.reading.ReadingRepository;
import com.carle7.bpmonitor.schedule.Schedule;
import com.carle7.bpmonitor.schedule.ScheduleNames;
import com.carle7.bpmonitor.schedule.ScheduleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

/** Emails each user a reminder shortly before a reading is due (as set in the schedule), once per reading. */
@Service
public class ReminderService {

    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);

    private final ScheduleRepository schedules;
    private final ReadingRepository readings;
    private final ReminderLogRepository sentLog;
    private final JavaMailSender sender;
    private final AppProperties props;
    private final Clock clock;
    private final DemoAccount demo;

    public ReminderService(ScheduleRepository schedules, ReadingRepository readings, ReminderLogRepository sentLog,
                           JavaMailSender sender, AppProperties props, Clock clock, DemoAccount demo) {
        this.demo = demo;
        this.schedules = schedules;
        this.readings = readings;
        this.sentLog = sentLog;
        this.sender = sender;
        this.props = props;
        this.clock = clock;
    }

    @Scheduled(fixedDelay = 60_000, initialDelay = 20_000)
    public void sendDueReminders() {
        if (!props.reminders().enabled()) {
            return;
        }
        try {
            sendDueReminders(Instant.now(clock));
        } catch (RuntimeException e) {
            log.error("Reminder run failed", e);
        }
    }

    /** Sends every reminder whose time has come (and whose reading is not yet due) at the given moment. */
    public int sendDueReminders(Instant now) {
        LocalDate utcDay = LocalDate.ofInstant(now, ZoneId.of("UTC"));
        int sent = 0;
        // padded by a day each side: users are in different time zones
        for (Schedule schedule : schedules.findReminderCandidates(utcDay.minusDays(1), utcDay.plusDays(1))) {
            if (demo.isDemo(schedule.getUser())) continue;   // the shared Demo account never gets emails
            ZoneId zone = schedule.getUser().zone();
            ZonedDateTime zNow = now.atZone(zone);
            List<LocalTime> times = schedule.times();
            // today's readings and tomorrow's (a reading just after midnight is reminded shortly before it)
            for (LocalDate date = zNow.toLocalDate(); !date.isAfter(zNow.toLocalDate().plusDays(1)); date = date.plusDays(1)) {
                if (date.isBefore(schedule.getStartDate()) || date.isAfter(schedule.getEndDate())) continue;
                for (int slot = 0; slot < times.size(); slot++) {
                    ZonedDateTime due = ReadingGrid.due(times, date, slot, zone);
                    ZonedDateTime remindAt = due.minusMinutes(schedule.getReminderMinutesBefore());
                    if (zNow.isBefore(remindAt) || !zNow.isBefore(due)) continue;
                    if (sendOne(schedule, date, slot, due, now)) sent++;
                }
            }
        }
        return sent;
    }

    private boolean sendOne(Schedule schedule, LocalDate date, int slot, ZonedDateTime due, Instant now) {
        Long id = schedule.getId();
        if (readings.existsByScheduleIdAndReadingDateAndSlotIndex(id, date, slot)
                || sentLog.existsByScheduleIdAndReadingDateAndSlotIndex(id, date, slot)) {
            return false;
        }
        try {
            sentLog.saveAndFlush(new ReminderLog(id, date, slot, now));
        } catch (DataIntegrityViolationException alreadySent) {
            return false;
        }

        String enterUrl = props.baseUrl() + "/?schedule=" + id + "&date=" + date + "&slot=" + slot;
        String offUrl = props.baseUrl() + "/reminders-off?token=" + schedule.getReminderToken();
        String when = due.toLocalTime() + " on " + ScheduleNames.tableDate(date);
        String firstName = schedule.getUser().getFullName().split("\\s+")[0];

        String text = "Hi " + firstName + ",\n\nYour blood pressure reading is due at " + when + ".\n\n"
                + "Enter your reading:\n" + enterUrl + "\n\n"
                + "To stop these reminders for this schedule:\n" + offUrl + "\n";
        String html = "<div style=\"font-family:Arial,Helvetica,sans-serif;color:#1d2733;font-size:16px\">"
                + "<p>Hi " + HtmlUtils.htmlEscape(firstName) + ",</p>"
                + "<p>Your blood pressure reading is due at <strong>" + when + "</strong>.</p>"
                + "<p><a href=\"" + enterUrl + "\" style=\"display:inline-block;padding:12px 20px;background:#0f766e;"
                + "color:#ffffff;text-decoration:none;border-radius:8px;font-weight:bold\">Enter your reading</a></p>"
                + "<p style=\"font-size:13px;color:#5b6b7b\">Don't want these reminders? "
                + "<a href=\"" + offUrl + "\">Turn off reminders for this schedule</a>.</p></div>";

        if (props.mail().logLinks()) {
            log.warn("DEV reminder link for {}: {}  (off: {})", schedule.getUser().getEmail(), enterUrl, offUrl);
        }
        try {
            var message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(props.mail().from());
            helper.setTo(schedule.getUser().getEmail());
            helper.setSubject("Blood pressure reading due at " + due.toLocalTime());
            helper.setText(text, html);
            sender.send(message);
            return true;
        } catch (MessagingException | MailException e) {
            log.error("Failed to send reminder for schedule {} to {}: {}", id, schedule.getUser().getEmail(), e.getMessage());
            return false;
        }
    }
}
