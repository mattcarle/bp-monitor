package com.carle7.bpmonitor.reading;

import com.carle7.bpmonitor.schedule.Schedule;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The readings of a schedule laid out as the table the user sees: a row per day, a cell per reading time, with each
 * cell entered / missing / pending, the averages (which the schedule can set to leave out
 * the highest and lowest readings), the highest and lowest readings, and the summary counts.
 * Pure calculation, so it is used both for the page and for the emailed results.
 */
public final class ReadingGrid {

    /** DUE: not entered, and past its reminder time (but the next reading isn't due yet). Counted as pending. */
    public enum Status { ENTERED, MISSING, DUE, PENDING }

    public enum Extreme { HIGH, LOW }

    public record Cell(Status status, Integer systolic, Integer diastolic, Instant enteredAt, Extreme extreme) {
    }

    public record Row(LocalDate date, List<Cell> cells) {
    }

    public record Average(int systolic, int diastolic) {
    }

    public record Summary(int readings, int missing, int pending) {
    }

    public record Grid(List<LocalTime> times, List<Row> rows, List<Average> averages, Average overall, Summary summary) {
    }

    private ReadingGrid() {
    }

    public static Grid build(Schedule schedule, List<Reading> readings, ZoneId zone, Instant nowInstant) {
        List<LocalTime> times = schedule.times();
        ZonedDateTime now = nowInstant.atZone(zone);

        Map<String, Reading> byCell = new HashMap<>();
        for (Reading r : readings) {
            byCell.put(r.getReadingDate() + "#" + r.getSlotIndex(), r);
        }

        // highest / lowest by systolic + diastolic (the same ordering as their average); only one reading is each,
        // the earliest if several tie, and neither if they are all the same
        Reading highest = null;
        Reading lowest = null;
        for (Reading r : readings.stream()
                .sorted(Comparator.comparing(Reading::getReadingDate).thenComparingInt(Reading::getSlotIndex)).toList()) {
            if (highest == null || score(r) > score(highest)) highest = r;
            if (lowest == null || score(r) < score(lowest)) lowest = r;
        }
        boolean distinct = highest != null && score(highest) != score(lowest);

        List<Row> rows = new ArrayList<>();
        int entered = 0;
        int averaged = 0;
        int missing = 0;
        int pending = 0;
        long[] sumSys = new long[times.size()];
        long[] sumDia = new long[times.size()];
        int[] count = new int[times.size()];
        long totalSys = 0;
        long totalDia = 0;

        for (LocalDate date = schedule.getStartDate(); !date.isAfter(schedule.getEndDate()); date = date.plusDays(1)) {
            List<Cell> cells = new ArrayList<>();
            for (int slot = 0; slot < times.size(); slot++) {
                Reading r = byCell.get(date + "#" + slot);
                if (r != null) {
                    Extreme extreme = !distinct ? null : r == highest ? Extreme.HIGH : r == lowest ? Extreme.LOW : null;
                    cells.add(new Cell(Status.ENTERED, r.getSystolic(), r.getDiastolic(), r.getEnteredAt(), extreme));
                    entered++;
                    if (extreme != null && schedule.isExcludeExtremes()) {
                        continue; // shown and counted, but left out of the averages
                    }
                    averaged++;
                    sumSys[slot] += r.getSystolic();
                    sumDia[slot] += r.getDiastolic();
                    count[slot]++;
                    totalSys += r.getSystolic();
                    totalDia += r.getDiastolic();
                } else if (now.isAfter(nextDue(schedule, times, date, slot, zone))) {
                    cells.add(new Cell(Status.MISSING, null, null, null, null));
                    missing++;
                } else {
                    boolean due = !now.isBefore(due(times, date, slot, zone).minusMinutes(schedule.getReminderMinutesBefore()));
                    cells.add(new Cell(due ? Status.DUE : Status.PENDING, null, null, null, null));
                    pending++;
                }
            }
            rows.add(new Row(date, cells));
        }

        List<Average> averages = new ArrayList<>();
        for (int slot = 0; slot < times.size(); slot++) {
            averages.add(count[slot] == 0 ? null : average(sumSys[slot], sumDia[slot], count[slot]));
        }
        Average overall = averaged == 0 ? null : average(totalSys, totalDia, averaged);
        return new Grid(times, rows, averages, overall, new Summary(entered, missing, pending));
    }

    /**
     * When the reading after this one is due. A reading is missing once that moment has passed. After the last
     * reading of a day that is the first reading of the next day; after the schedule's last reading, the end of its day.
     */
    static ZonedDateTime nextDue(Schedule schedule, List<LocalTime> times, LocalDate date, int slot, ZoneId zone) {
        if (slot + 1 < times.size()) {
            return ZonedDateTime.of(date, times.get(slot + 1), zone);
        }
        if (date.isBefore(schedule.getEndDate())) {
            return ZonedDateTime.of(date.plusDays(1), times.get(0), zone);
        }
        return date.plusDays(1).atStartOfDay(zone);
    }

    /** The moment the reading is due. */
    public static ZonedDateTime due(List<LocalTime> times, LocalDate date, int slot, ZoneId zone) {
        return ZonedDateTime.of(date, times.get(slot), zone);
    }

    private static int score(Reading r) {
        return r.getSystolic() + r.getDiastolic();
    }

    private static Average average(long sys, long dia, int n) {
        return new Average((int) Math.round((double) sys / n), (int) Math.round((double) dia / n));
    }
}
