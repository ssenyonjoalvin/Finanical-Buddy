package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Optional;

/**
 * Projection windows, always built from an "as of" date (normally today), never from a plan's start date.
 * All ranges are inclusive on both ends.
 */
public final class Windows {
    private Windows() {}

    public static final String MONTH = "MONTH", ISO_WEEK = "ISO_WEEK", NEXT_7_DAYS = "NEXT_7_DAYS",
            YEAR = "YEAR", NEXT_12_MONTHS = "NEXT_12_MONTHS";

    public static DateRange of(String window, LocalDate asOf) {
        switch (window) {
            case MONTH: return calendarMonth(asOf);
            case ISO_WEEK: return isoWeek(asOf);
            case NEXT_7_DAYS: return next7Days(asOf);
            case YEAR: return calendarYear(asOf);
            case NEXT_12_MONTHS: return next12Months(asOf);
            default: throw new IllegalArgumentException("Unknown projection window");
        }
    }

    /** The whole calendar month containing asOf. */
    public static DateRange calendarMonth(LocalDate asOf) { return FinanceMath.month(asOf); }

    /** Monday to Sunday of the ISO week containing asOf (ISO week 53 and year boundaries included). */
    public static DateRange isoWeek(LocalDate asOf) { return FinanceMath.week(asOf); }

    /** asOf and the six days after it. */
    public static DateRange next7Days(LocalDate asOf) { return new DateRange(asOf, asOf.plusDays(6)); }

    /** 1 January to 31 December of asOf's year. */
    public static DateRange calendarYear(LocalDate asOf) {
        return new DateRange(LocalDate.of(asOf.getYear(), 1, 1), LocalDate.of(asOf.getYear(), 12, 31));
    }

    /** asOf up to the day before the same date twelve months later (31 Jan → 30 Jan next year). */
    public static DateRange next12Months(LocalDate asOf) {
        return new DateRange(asOf, asOf.plusMonths(12).minusDays(1));
    }

    /** Days of asOf's month before asOf; empty on the 1st. */
    public static Optional<DateRange> monthPassed(LocalDate asOf) {
        LocalDate first = asOf.withDayOfMonth(1);
        return asOf.equals(first) ? Optional.empty() : Optional.of(new DateRange(first, asOf.minusDays(1)));
    }

    /** asOf through the end of its month (today counts as remaining: its spending is still ahead). */
    public static DateRange monthRemaining(LocalDate asOf) {
        return new DateRange(asOf, YearMonth.from(asOf).atEndOfMonth());
    }
}
