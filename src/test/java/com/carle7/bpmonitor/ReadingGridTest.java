package com.carle7.bpmonitor;

import com.carle7.bpmonitor.reading.Reading;
import com.carle7.bpmonitor.reading.ReadingGrid;
import com.carle7.bpmonitor.reading.ReadingGrid.Extreme;
import com.carle7.bpmonitor.reading.ReadingGrid.Grid;
import com.carle7.bpmonitor.reading.ReadingGrid.Status;
import com.carle7.bpmonitor.schedule.Schedule;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReadingGridTest {

    private static final ZoneId LONDON = ZoneId.of("Europe/London");

    private static Schedule schedule(String start, String end, String... times) {
        Schedule s = new Schedule(null, "token");
        s.setReminderMinutesBefore(5);
        s.setStartDate(LocalDate.parse(start));
        s.setEndDate(LocalDate.parse(end));
        s.setReadingsPerDay(times.length);
        s.setTimes(java.util.Arrays.stream(times).map(LocalTime::parse).toList());
        return s;
    }

    private static Reading reading(Schedule s, String date, int slot, int sys, int dia) {
        Reading r = new Reading(s, LocalDate.parse(date), slot);
        r.set(sys, dia, Instant.parse("2026-12-17T08:00:00Z"));
        return r;
    }

    private static Instant at(String date, String time) {
        return ZonedDateTime.of(LocalDate.parse(date), LocalTime.parse(time), LONDON).toInstant();
    }

    @Test
    void readingIsMissingOnlyOnceTheNextReadingIsDue() {
        Schedule s = schedule("2026-12-17", "2026-12-18", "08:00", "17:00");

        Grid before = ReadingGrid.build(s, List.of(), LONDON, at("2026-12-17", "16:59"));
        assertThat(before.rows().get(0).cells().get(0).status()).isEqualTo(Status.DUE);

        Grid after = ReadingGrid.build(s, List.of(), LONDON, at("2026-12-17", "17:01"));
        assertThat(after.rows().get(0).cells().get(0).status()).isEqualTo(Status.MISSING);
        // the 17:00 reading is only missing once the next day's 08:00 is due; it is Due once 16:55 has passed
        assertThat(after.rows().get(0).cells().get(1).status()).isEqualTo(Status.DUE);
        assertThat(after.summary().missing()).isEqualTo(1);
        assertThat(after.summary().pending()).isEqualTo(3);

        Grid nextDay = ReadingGrid.build(s, List.of(), LONDON, at("2026-12-18", "08:01"));
        assertThat(nextDay.rows().get(0).cells().get(1).status()).isEqualTo(Status.MISSING);
    }

    @Test
    void readingIsDueOnceItsReminderTimeHasPassed() {
        Schedule s = schedule("2026-12-17", "2026-12-17", "08:00", "17:00");
        assertThat(ReadingGrid.build(s, List.of(), LONDON, at("2026-12-17", "07:54")).rows().get(0).cells().get(0).status()).isEqualTo(Status.PENDING);
        Grid g = ReadingGrid.build(s, List.of(), LONDON, at("2026-12-17", "07:55"));
        assertThat(g.rows().get(0).cells().get(0).status()).isEqualTo(Status.DUE);
        assertThat(g.rows().get(0).cells().get(1).status()).isEqualTo(Status.PENDING);
        assertThat(g.summary().pending()).isEqualTo(2); // due readings still count as pending
    }

    @Test
    void lastReadingOfScheduleIsMissingAfterItsDayEnds() {
        Schedule s = schedule("2026-12-17", "2026-12-17", "08:00", "17:00");
        assertThat(ReadingGrid.build(s, List.of(), LONDON, at("2026-12-17", "23:59")).rows().get(0).cells().get(1).status())
                .isEqualTo(Status.DUE);
        assertThat(ReadingGrid.build(s, List.of(), LONDON, at("2026-12-18", "00:01")).rows().get(0).cells().get(1).status())
                .isEqualTo(Status.MISSING);
    }

    @Test
    void enteredReadingsAreNeverMissingAndSummaryCountsThem() {
        Schedule s = schedule("2026-12-17", "2026-12-18", "08:00", "17:00");
        Grid grid = ReadingGrid.build(s, List.of(reading(s, "2026-12-17", 0, 130, 80)), LONDON, at("2026-12-20", "09:00"));
        assertThat(grid.rows().get(0).cells().get(0).status()).isEqualTo(Status.ENTERED);
        assertThat(grid.summary().readings()).isEqualTo(1);
        assertThat(grid.summary().missing()).isEqualTo(3);
        assertThat(grid.summary().pending()).isZero();
    }

    @Test
    void averagesAndExtremes() {
        Schedule s = schedule("2026-12-17", "2026-12-18", "08:00", "17:00");
        List<Reading> readings = List.of(
                reading(s, "2026-12-17", 0, 130, 80),
                reading(s, "2026-12-17", 1, 140, 90),
                reading(s, "2026-12-18", 0, 120, 70),
                reading(s, "2026-12-18", 1, 135, 85));
        Grid grid = ReadingGrid.build(s, readings, LONDON, at("2026-12-19", "09:00"));

        assertThat(grid.averages().get(0)).isEqualTo(new ReadingGrid.Average(125, 75));
        assertThat(grid.averages().get(1)).isEqualTo(new ReadingGrid.Average(138, 88)); // 137.5 / 87.5 round up
        assertThat(grid.overall()).isEqualTo(new ReadingGrid.Average(131, 81));
        assertThat(grid.rows().get(0).cells().get(1).extreme()).isEqualTo(Extreme.HIGH);
        assertThat(grid.rows().get(1).cells().get(0).extreme()).isEqualTo(Extreme.LOW);
        assertThat(grid.rows().get(0).cells().get(0).extreme()).isNull();
    }

    @Test
    void averagesCanExcludeTheHighestAndLowestReadings() {
        Schedule s = schedule("2026-12-17", "2026-12-18", "08:00", "17:00");
        s.setExcludeExtremes(true);
        List<Reading> readings = List.of(
                reading(s, "2026-12-17", 0, 130, 80),
                reading(s, "2026-12-17", 1, 160, 100), // highest
                reading(s, "2026-12-18", 0, 100, 60),  // lowest
                reading(s, "2026-12-18", 1, 134, 84));
        Grid grid = ReadingGrid.build(s, readings, LONDON, at("2026-12-19", "09:00"));

        assertThat(grid.averages()).containsExactly(new ReadingGrid.Average(130, 80), new ReadingGrid.Average(134, 84));
        assertThat(grid.overall()).isEqualTo(new ReadingGrid.Average(132, 82));
        assertThat(grid.summary().readings()).isEqualTo(4);
        assertThat(grid.rows().get(0).cells().get(1).extreme()).isEqualTo(Extreme.HIGH);
    }

    @Test
    void noAverageWhenEveryReadingIsExcluded() {
        Schedule s = schedule("2026-12-17", "2026-12-17", "08:00", "17:00");
        s.setExcludeExtremes(true);
        Grid grid = ReadingGrid.build(s, List.of(reading(s, "2026-12-17", 0, 130, 80), reading(s, "2026-12-17", 1, 140, 90)),
                LONDON, at("2026-12-17", "18:00"));
        assertThat(grid.averages()).containsOnlyNulls();
        assertThat(grid.overall()).isNull();
    }

    @Test
    void onlyTheEarliestOfTiedReadingsIsHighestOrLowest() {
        Schedule s = schedule("2026-12-17", "2026-12-18", "08:00", "17:00");
        s.setExcludeExtremes(true);
        List<Reading> readings = List.of( // deliberately not in date order
                reading(s, "2026-12-18", 1, 100, 60),
                reading(s, "2026-12-18", 0, 160, 100),
                reading(s, "2026-12-17", 1, 100, 60),
                reading(s, "2026-12-17", 0, 160, 100));
        Grid grid = ReadingGrid.build(s, readings, LONDON, at("2026-12-19", "09:00"));

        assertThat(grid.rows().get(0).cells()).extracting(ReadingGrid.Cell::extreme).containsExactly(Extreme.HIGH, Extreme.LOW);
        assertThat(grid.rows().get(1).cells()).extracting(ReadingGrid.Cell::extreme).containsOnlyNulls();
        assertThat(grid.overall()).isEqualTo(new ReadingGrid.Average(130, 80)); // the later two are averaged
    }

    @Test
    void noExtremesWhenAllReadingsAreEqual() {
        Schedule s = schedule("2026-12-17", "2026-12-17", "08:00", "17:00");
        Grid grid = ReadingGrid.build(s, List.of(reading(s, "2026-12-17", 0, 130, 80), reading(s, "2026-12-17", 1, 130, 80)),
                LONDON, at("2026-12-17", "18:00"));
        assertThat(grid.rows().get(0).cells()).allMatch(c -> c.extreme() == null);
    }
}
