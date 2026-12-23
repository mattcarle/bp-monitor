package com.carle7.bpmonitor.schedule;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import com.carle7.bpmonitor.user.AppUser;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;

/** A period over which a user records blood pressure readings, at fixed times each day. */
@Entity
@Table(name = "schedule")
public class Schedule {

    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "readings_per_day", nullable = false)
    private int readingsPerDay;

    /** The time of each daily reading, ascending, as comma-separated HH:mm (e.g. "08:00,20:00"). */
    @Column(name = "reading_times", nullable = false, length = 100)
    private String readingTimes;

    @Column(name = "reminders_enabled", nullable = false)
    private boolean remindersEnabled;

    @Column(name = "reminder_minutes_before", nullable = false)
    private int reminderMinutesBefore;

    @Column(length = 1000)
    private String notes;

    @Column(nullable = false)
    private boolean completed;

    /** Leave the highest and lowest readings out of the averages. */
    @ColumnDefault("false") // so that the column can be added to a table that already has schedules
    @Column(name = "exclude_extremes", nullable = false)
    private boolean excludeExtremes;

    @Column(name = "last_emailed_to", length = 1000)
    private String lastEmailedTo;

    @Column(name = "last_emailed_at")
    private Instant lastEmailedAt;

    /** Secret in the "turn off reminders" link of reminder emails. */
    @Column(name = "reminder_token", nullable = false, unique = true, length = 64)
    private String reminderToken;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Schedule() {
        // for JPA
    }

    public Schedule(AppUser user, String reminderToken) {
        this.user = user;
        this.reminderToken = reminderToken;
    }

    public Long getId() { return id; }
    public AppUser getUser() { return user; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public int getReadingsPerDay() { return readingsPerDay; }
    public boolean isRemindersEnabled() { return remindersEnabled; }
    public int getReminderMinutesBefore() { return reminderMinutesBefore; }
    public String getNotes() { return notes; }
    public boolean isCompleted() { return completed; }
    public boolean isExcludeExtremes() { return excludeExtremes; }
    public String getLastEmailedTo() { return lastEmailedTo; }
    public Instant getLastEmailedAt() { return lastEmailedAt; }
    public String getReminderToken() { return reminderToken; }

    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public void setEndDate(LocalDate endDate) { this.endDate = endDate; }
    public void setReadingsPerDay(int readingsPerDay) { this.readingsPerDay = readingsPerDay; }
    public void setRemindersEnabled(boolean remindersEnabled) { this.remindersEnabled = remindersEnabled; }
    public void setReminderMinutesBefore(int minutes) { this.reminderMinutesBefore = minutes; }
    public void setNotes(String notes) { this.notes = notes; }
    public void setCompleted(boolean completed) { this.completed = completed; }

    public void setExcludeExtremes(boolean excludeExtremes) { this.excludeExtremes = excludeExtremes; }

    public void setEmailed(String recipients, Instant at) {
        this.lastEmailedTo = recipients;
        this.lastEmailedAt = at;
    }

    public List<LocalTime> times() {
        return Arrays.stream(readingTimes.split(",")).map(s -> LocalTime.parse(s, TIME)).toList();
    }

    public void setTimes(List<LocalTime> times) {
        this.readingTimes = String.join(",", times.stream().map(t -> t.format(TIME)).toList());
    }

    /** The auto-generated name, e.g. "Mon 14 Dec to Sun 20 Dec" (with years, if not within the current year). */
    public String name(LocalDate today) {
        return ScheduleNames.name(startDate, endDate, today);
    }
}
