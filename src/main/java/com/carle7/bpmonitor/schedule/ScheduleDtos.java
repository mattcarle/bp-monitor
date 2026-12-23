package com.carle7.bpmonitor.schedule;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import com.carle7.bpmonitor.reading.ReadingGrid;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class ScheduleDtos {

    private ScheduleDtos() {
    }

    public record ScheduleRequest(
            @NotNull(message = "Start date is required") LocalDate startDate,
            @NotNull(message = "End date is required") LocalDate endDate,
            @NotNull(message = "Readings per day is required") Integer readingsPerDay,
            @NotNull(message = "Reading times are required") List<String> readingTimes,
            boolean remindersEnabled,
            Integer reminderMinutesBefore,
            @Size(max = 1000, message = "Notes can be at most 1000 characters") String notes,
            boolean completed,
            boolean excludeExtremes) {
        public ScheduleRequest withNotes(String newNotes) {
            return new ScheduleRequest(startDate, endDate, readingsPerDay, readingTimes, remindersEnabled, reminderMinutesBefore, newNotes, completed, excludeExtremes);
        }
    }

    public record ScheduleDto(
            Long id,
            String name,
            LocalDate startDate,
            LocalDate endDate,
            int readingsPerDay,
            List<String> readingTimes,
            boolean remindersEnabled,
            int reminderMinutesBefore,
            String notes,
            boolean completed,
            boolean excludeExtremes,
            String lastEmailedTo,
            Instant lastEmailedAt,
            /** Whether any readings are entered; if so the number of readings and their times are fixed. */
            boolean hasReadings) {
    }

    public record GridDto(ScheduleDto schedule, List<String> times, List<ReadingGrid.Row> rows,
                          List<ReadingGrid.Average> averages, ReadingGrid.Average overall,
                          ReadingGrid.Summary summary) {
    }

    public record ReadingRequest(
            @NotNull(message = "Date is required") LocalDate date,
            @NotNull(message = "Reading time is required") Integer slot,
            @NotNull(message = "Systolic is required") Integer systolic,
            @NotNull(message = "Diastolic is required") Integer diastolic) {
    }

    public record EmailResultsRequest(@NotNull(message = "Enter at least one email address") List<String> recipients) {
    }

    public record ReminderOffRequest(@NotNull String token) {
    }

    public record ReminderOffResponse(String scheduleName) {
    }
}
