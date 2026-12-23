package com.carle7.bpmonitor.results;

import com.carle7.bpmonitor.demo.DemoAccount;
import jakarta.mail.MessagingException;
import com.carle7.bpmonitor.auth.api.ApiException;
import com.carle7.bpmonitor.auth.api.Dtos;
import com.carle7.bpmonitor.config.AppProperties;
import com.carle7.bpmonitor.reading.ReadingGrid;
import com.carle7.bpmonitor.reading.ReadingGrid.Cell;
import com.carle7.bpmonitor.reading.ReadingGrid.Grid;
import com.carle7.bpmonitor.reading.ReadingRepository;
import com.carle7.bpmonitor.schedule.Schedule;
import com.carle7.bpmonitor.schedule.ScheduleNames;
import com.carle7.bpmonitor.schedule.ScheduleRepository;
import com.carle7.bpmonitor.user.AppUser;
import com.carle7.bpmonitor.user.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Emails a completed schedule's readings, with the user's details, to one or more addresses. */
@Service
public class ResultsMailService {

    private static final Logger log = LoggerFactory.getLogger(ResultsMailService.class);
    private static final Pattern EMAIL = Pattern.compile(Dtos.EMAIL_REGEX);
    private static final int MAX_RECIPIENTS = 10;
    private static final DateTimeFormatter DOB = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private final ScheduleRepository schedules;
    private final ReadingRepository readings;
    private final AppUserRepository users;
    private final JavaMailSender sender;
    private final AppProperties props;
    private final Clock clock;
    private final DemoAccount demo;

    public ResultsMailService(ScheduleRepository schedules, ReadingRepository readings, AppUserRepository users,
                              JavaMailSender sender, AppProperties props, Clock clock, DemoAccount demo) {
        this.demo = demo;
        this.schedules = schedules;
        this.readings = readings;
        this.users = users;
        this.sender = sender;
        this.props = props;
        this.clock = clock;
    }

    @Transactional
    public void emailResults(String subject, Long scheduleId, List<String> recipientInput) {
        AppUser user = users.findByExternalId(subject).orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Not logged in."));
        if (demo.isDemo(user)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Emailing results is turned off in the Demo account.");
        }
        Schedule schedule = schedules.findByIdAndUserId(scheduleId, user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Schedule not found."));
        if (!schedule.isCompleted()) {
            throw new ApiException(HttpStatus.CONFLICT, "Mark the schedule as complete before emailing the results.");
        }
        List<String> recipients = parseRecipients(recipientInput);

        ZoneId zone = user.zone();
        Instant now = Instant.now(clock);
        Grid grid = ReadingGrid.build(schedule, readings.findByScheduleId(scheduleId), zone, now);
        String name = schedule.name(LocalDate.now(clock.withZone(zone)));

        try {
            var message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(props.mail().from());
            helper.setTo(recipients.toArray(String[]::new));
            helper.setReplyTo(user.getEmail());
            helper.setSubject("Blood pressure readings: " + user.getFullName() + ", " + name);
            helper.setText(text(user, schedule, name, grid), html(user, schedule, name, grid));
            sender.send(message);
        } catch (MessagingException | MailException e) {
            log.error("Failed to email results of schedule {} to {}: {}", scheduleId, recipients, e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "The email could not be sent. Please try again later.");
        }
        schedule.setEmailed(String.join(", ", recipients), now);
    }

    public static List<String> parseRecipients(List<String> input) {
        Set<String> found = new LinkedHashSet<>();
        for (String entry : input) {
            for (String part : entry.split("[,;\\s]+")) {
                String address = part.trim();
                if (address.isEmpty()) continue;
                if (!EMAIL.matcher(address).matches() || address.length() > 254) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "\"" + address + "\" is not a valid email address.");
                }
                found.add(address);
            }
        }
        if (found.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter at least one email address.");
        }
        if (found.size() > MAX_RECIPIENTS) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Enter at most " + MAX_RECIPIENTS + " email addresses.");
        }
        return new ArrayList<>(found);
    }

    // ---------------------------------------------------------------------------------------------------------

    private static final String EXCLUDED_NOTE = "The highest and lowest readings are excluded from the average calculation.";

    static String html(AppUser user, Schedule schedule, String name, Grid grid) {
        String cell = "padding:6px 10px;border:1px solid #d0d7de;text-align:center;";
        StringBuilder b = new StringBuilder();
        b.append("<div style=\"font-family:Arial,Helvetica,sans-serif;color:#1d2733;font-size:15px\">");
        b.append("<h2 style=\"margin:0 0 12px\">Blood pressure readings</h2>");
        b.append("<table style=\"border-collapse:collapse;margin-bottom:16px\">");
        detailRow(b, "Name", user.getFullName());
        detailRow(b, "Date of birth", DOB.format(user.getDateOfBirth()));
        detailRow(b, "Gender", user.getGender().label());
        detailRow(b, "Schedule", name);
        b.append("</table>");

        b.append("<table style=\"border-collapse:collapse\"><thead><tr><th style=\"").append(cell).append("\"></th>");
        for (LocalTime t : grid.times()) {
            b.append("<th style=\"").append(cell).append("background:#f0f3f6\">").append(t).append("</th>");
        }
        b.append("</tr></thead><tbody>");
        for (var row : grid.rows()) {
            b.append("<tr><td style=\"").append(cell).append("text-align:left;white-space:nowrap\">")
                    .append(ScheduleNames.tableDate(row.date())).append("</td>");
            for (Cell c : row.cells()) {
                b.append("<td style=\"").append(cell).append(cellStyle(c)).append("\">").append(cellText(c)).append("</td>");
            }
            b.append("</tr>");
        }
        b.append("<tr><td style=\"").append(cell).append("text-align:left;font-weight:bold\">Average</td>");
        for (var avg : grid.averages()) {
            b.append("<td style=\"").append(cell).append("font-weight:bold;background:#f0f3f6\">")
                    .append(avg == null ? "–" : avg.systolic() + "/" + avg.diastolic()).append("</td>");
        }
        b.append("</tr><tr><td style=\"").append(cell).append("text-align:left;font-weight:bold\">Overall average</td>")
                .append("<td colspan=\"").append(grid.times().size()).append("\" style=\"").append(cell)
                .append("font-weight:bold;background:#f0f3f6\">")
                .append(grid.overall() == null ? "–" : grid.overall().systolic() + "/" + grid.overall().diastolic())
                .append("</td></tr></tbody></table>");

        if (schedule.isExcludeExtremes()) {
            b.append("<p style=\"margin:12px 0\"><strong>").append(EXCLUDED_NOTE).append("</strong></p>");
        }

        b.append("<p style=\"margin:12px 0\">").append(summary(grid)).append("</p>");
        b.append("<p style=\"font-size:13px;color:#5b6b7b\">Highest reading in red, lowest in green. "
                + "Readings are systolic/diastolic in mmHg.</p>");
        if (schedule.getNotes() != null) {
            b.append("<p><strong>Notes:</strong> ").append(HtmlUtils.htmlEscape(schedule.getNotes()).replace("\n", "<br>"))
                    .append("</p>");
        }
        b.append("</div>");
        return b.toString();
    }

    private static void detailRow(StringBuilder b, String label, String value) {
        b.append("<tr><td style=\"padding:2px 16px 2px 0;color:#5b6b7b\">").append(label)
                .append("</td><td style=\"padding:2px 0;font-weight:bold\">").append(HtmlUtils.htmlEscape(value))
                .append("</td></tr>");
    }

    private static String cellStyle(Cell c) {
        if (c.extreme() == ReadingGrid.Extreme.HIGH) return "background:#fde2e0;color:#b42318;font-weight:bold;";
        if (c.extreme() == ReadingGrid.Extreme.LOW) return "background:#d9f2e3;color:#067647;font-weight:bold;";
        if (c.status() == ReadingGrid.Status.MISSING) return "background:#fff1d6;color:#9a6700;";
        if (c.status() == ReadingGrid.Status.DUE) return "background:#dbeafe;color:#1d4ed8;font-weight:bold;";
        if (c.status() == ReadingGrid.Status.PENDING) return "color:#8a97a5;";
        return "";
    }

    private static String cellText(Cell c) {
        return switch (c.status()) {
            case ENTERED -> c.systolic() + "/" + c.diastolic();
            case MISSING -> "Missing";
            case DUE -> "Due";
            case PENDING -> "–";
        };
    }

    private static String summary(Grid grid) {
        var s = grid.summary();
        return s.readings() + " readings, " + s.missing() + " missing, " + s.pending() + " pending";
    }

    static String text(AppUser user, Schedule schedule, String name, Grid grid) {
        StringBuilder b = new StringBuilder();
        b.append("Blood pressure readings\n\n");
        b.append("Name: ").append(user.getFullName()).append('\n');
        b.append("Date of birth: ").append(DOB.format(user.getDateOfBirth())).append('\n');
        b.append("Gender: ").append(user.getGender().label()).append('\n');
        b.append("Schedule: ").append(name).append("\n\n");
        b.append(String.format("%-15s", ""));
        for (LocalTime t : grid.times()) b.append(String.format("%-10s", t));
        b.append('\n');
        for (var row : grid.rows()) {
            b.append(String.format("%-15s", ScheduleNames.tableDate(row.date())));
            for (Cell c : row.cells()) b.append(String.format("%-10s", cellText(c)));
            b.append('\n');
        }
        b.append(String.format("%-15s", "Average"));
        for (var avg : grid.averages()) b.append(String.format("%-10s", avg == null ? "-" : avg.systolic() + "/" + avg.diastolic()));
        b.append('\n');
        b.append("Overall average: ").append(grid.overall() == null ? "-" : grid.overall().systolic() + "/" + grid.overall().diastolic()).append('\n');
        if (schedule.isExcludeExtremes()) b.append(EXCLUDED_NOTE).append('\n');
        b.append('\n').append(summary(grid)).append('\n');
        if (schedule.getNotes() != null) b.append("\nNotes: ").append(schedule.getNotes()).append('\n');
        return b.toString();
    }
}
