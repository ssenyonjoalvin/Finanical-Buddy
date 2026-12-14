package com.example.financebuddy.domain;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;

/**
 * Dates of recurring entries (schedules and reminders). Pure Java, no Android, so it is unit-tested on the JVM.
 *
 * Every occurrence is derived from a fixed ANCHOR date (the schedule's first date), never from the previous
 * occurrence. Chaining "previous + 1 month" loses information each time a short month clamps the day:
 * 31 Jan → 28 Feb → 28 Mar → 28 Apr … (the bug this class fixes). Anchoring keeps it:
 * 31 Jan → 28 Feb → 31 Mar → 30 Apr.
 */
public final class RecurrenceEngine {
    private RecurrenceEngine() { }

    /**
     * The k-th occurrence of a schedule (k = 0 is the anchor itself).
     *
     * Computed from the anchor in one step (anchor + k units). java.time clamps to the last valid day of a
     * shorter target month (31 Jan + 1 month = 28 Feb) but, because each call starts again from the anchor,
     * the clamp never carries over: 31 Jan + 2 months = 31 Mar. Leap days work the same way for YEARLY.
     *
     * @throws IllegalArgumentException for k &lt; 0 or an unknown frequency
     */
    public static LocalDate occurrence(LocalDate anchor, String frequency, long k) {
        if (k < 0) throw new IllegalArgumentException("Occurrence index must not be negative");
        switch (frequency) {
            case "DAILY": return anchor.plusDays(k);
            case "WEEKLY": return anchor.plusWeeks(k);
            case "MONTHLY": return anchor.plusMonths(k);
            case "YEARLY": return anchor.plusYears(k);
            default: throw new IllegalArgumentException("Unsupported recurrence frequency");
        }
    }

    /** First occurrence strictly after {@code after}. When {@code after} is before the anchor, that is the anchor. */
    public static LocalDate nextAfter(LocalDate anchor, String frequency, LocalDate after) {
        if (after.isBefore(anchor)) return anchor;
        // Start one unit below the estimate (clamped month-ends can be "early"), then step forward.
        long k = Math.max(0, unit(frequency).between(anchor, after) - 1);
        LocalDate date = occurrence(anchor, frequency, k);
        while (!date.isAfter(after)) date = occurrence(anchor, frequency, ++k);
        return date;
    }

    /** First occurrence on or after {@code date}. */
    public static LocalDate nextOnOrAfter(LocalDate anchor, String frequency, LocalDate date) {
        return nextAfter(anchor, frequency, date.minusDays(1));
    }

    /** Number of occurrences in [from, through]; 0 when {@code through} is before {@code from}. */
    public static long countBetween(LocalDate anchor, String frequency, LocalDate from, LocalDate through) {
        long count = 0;
        for (LocalDate date = nextOnOrAfter(anchor, frequency, from); !date.isAfter(through);
             date = nextAfter(anchor, frequency, date)) count++;
        return count;
    }

    /** The stored anchor, or {@code fallback} when none is stored (schedules created before schema v4). */
    public static LocalDate anchorOrDefault(String anchorDate, LocalDate fallback) {
        return anchorDate == null || anchorDate.isEmpty() ? fallback : LocalDate.parse(anchorDate);
    }

    /**
     * Data repair for schedules that already drifted before anchors existed.
     *
     * Drift can only move a MONTHLY/YEARLY schedule from a late day (29–31) to a shorter month's last day,
     * and from then on it stays on that day (28–30). So when the stored next date is on day 28–30 and the
     * schedule's earliest posted occurrence fell on a later day of the month, the earliest posted date is
     * the true anchor. Otherwise the next date is trusted as the anchor (it may be a deliberate user edit).
     *
     * @param next           the schedule's stored next date
     * @param earliestPosted earliest ledger/income date posted by this schedule, or null if none
     * @return the anchor to store, and the next date corrected onto the anchored day of the same month
     */
    public static LocalDate[] recoverAnchor(LocalDate next, LocalDate earliestPosted, String frequency) {
        boolean monthBased = "MONTHLY".equals(frequency) || "YEARLY".equals(frequency);
        boolean drifted = monthBased && earliestPosted != null
                && next.getDayOfMonth() >= 28 && next.getDayOfMonth() <= 30
                && earliestPosted.getDayOfMonth() > next.getDayOfMonth()
                && (!"YEARLY".equals(frequency) || earliestPosted.getMonth() == next.getMonth());
        if (!drifted) return new LocalDate[]{next, next};
        LocalDate correctedNext = nextOnOrAfter(earliestPosted, frequency, YearMonth.from(next).atDay(1));
        return new LocalDate[]{earliestPosted, correctedNext};
    }

    private static ChronoUnit unit(String frequency) {
        switch (frequency) {
            case "DAILY": return ChronoUnit.DAYS;
            case "WEEKLY": return ChronoUnit.WEEKS;
            case "MONTHLY": return ChronoUnit.MONTHS;
            case "YEARLY": return ChronoUnit.YEARS;
            default: throw new IllegalArgumentException("Unsupported recurrence frequency");
        }
    }
}
