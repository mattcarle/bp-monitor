package com.carle7.bpmonitor.schedule;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Formats dates the way the app shows them. */
public final class ScheduleNames {

    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH);
    private static final DateTimeFormatter WITH_YEAR = DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter TABLE = DateTimeFormatter.ofPattern("EEE dd-MMM-yy", Locale.ENGLISH);

    private ScheduleNames() {
    }

    /** "Mon 14 Dec to Sun 20 Dec"; the years are added when the range is not within the current year. */
    public static String name(LocalDate start, LocalDate end, LocalDate today) {
        boolean years = start.getYear() != today.getYear() || end.getYear() != today.getYear();
        DateTimeFormatter f = years ? WITH_YEAR : SHORT;
        return f.format(start) + " to " + f.format(end);
    }

    /** "Thu 17-Dec-26" */
    public static String tableDate(LocalDate date) {
        return TABLE.format(date);
    }
}
