package com.example.financebuddy.ui.common;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;

/** Dates as people read them. Records keep ISO dates (2026-12-26); only what is shown changes. */
public final class Dates {
    private Dates() {}
    private static DateTimeFormatter pattern(String p) { return DateTimeFormatter.ofPattern(p, Locale.getDefault()); }

    /** "26 Dec 2026": what a date field shows. {@link #parse} reads it back. */
    public static String field(LocalDate date) { return date.format(pattern("d MMM yyyy")); }

    /** Reads a date field: its own "26 Dec 2026", or an ISO date. */
    public static LocalDate parse(String text) {
        try { return LocalDate.parse(text.trim()); }
        catch (DateTimeParseException notIso) { return LocalDate.parse(text.trim(), pattern("d MMM yyyy")); }
    }

    /** "26 Dec"; the year is added only when it could be mistaken: another year, unless it is within the next six months. A stored value that isn't a date is shown as it is. */
    public static String day(String iso) { return day(iso, LocalDate.now()); }
    static String day(String iso, LocalDate today) {
        try { LocalDate d = LocalDate.parse(iso); boolean clear = d.getYear() == today.getYear() || d.isAfter(today) && d.isBefore(today.plusMonths(6)); return d.format(pattern(clear ? "d MMM" : "d MMM yyyy")); }
        catch (RuntimeException invalid) { return iso == null ? "" : iso; }
    }

    /** "1 – 26 Dec", "28 Nov – 26 Dec". */
    public static String range(LocalDate from, LocalDate to) { return range(from, to, LocalDate.now()); }
    static String range(LocalDate from, LocalDate to, LocalDate today) {
        boolean sameMonth = from.getYear() == to.getYear() && from.getMonth() == to.getMonth();
        return (sameMonth ? String.valueOf(from.getDayOfMonth()) : day(from.toString(), today)) + " – " + day(to.toString(), today);
    }
}
