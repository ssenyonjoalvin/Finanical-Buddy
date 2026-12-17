package com.example.financebuddy.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Phase 4.6: the periods of a repeating budget. Period n is always counted from the first start (never from the
 * previous period), so a budget starting on the 31st gives 31 Jan, 28 Feb, 31 Mar… without drifting, and the
 * periods are back to back with no gaps or overlaps.
 */
public final class BudgetPeriods {
    private BudgetPeriods() {}

    public static final class Period {
        public final int index;
        public final LocalDate start, end;
        Period(int index, LocalDate start, LocalDate end) { this.index = index; this.start = start; this.end = end; }
        public boolean contains(LocalDate d) { return !d.isBefore(start) && !d.isAfter(end); }
        @Override public boolean equals(Object o) { return o instanceof Period && ((Period) o).start.equals(start) && ((Period) o).end.equals(end); }
        @Override public int hashCode() { return start.hashCode() * 31 + end.hashCode(); }
        @Override public String toString() { return index + ":" + start + ".." + end; }
    }

    /** A one-off budget's only period. */
    public static Period single(LocalDate start, LocalDate end) { return new Period(0, start, end); }

    /** Period {@code n} (0 = the first) of a budget of kind {@code kind} (WEEKLY, MONTHLY, QUARTERLY, YEARLY, CUSTOM). */
    public static Period nth(String kind, LocalDate start, LocalDate firstEnd, int n) {
        if (n < 0) throw new IllegalArgumentException("Period number must not be negative");
        switch (kind) {
            case "WEEKLY": return new Period(n, start.plusWeeks(n), start.plusWeeks(n + 1L).minusDays(1));
            case "MONTHLY": return new Period(n, start.plusMonths(n), start.plusMonths(n + 1L).minusDays(1));
            case "QUARTERLY": return new Period(n, start.plusMonths(3L * n), start.plusMonths(3L * (n + 1)).minusDays(1));
            case "YEARLY": return new Period(n, start.plusYears(n), start.plusYears(n + 1L).minusDays(1));
            case "CUSTOM": {
                if (firstEnd.isBefore(start)) throw new IllegalArgumentException("Budget end must not be before its start");
                long days = ChronoUnit.DAYS.between(start, firstEnd) + 1;
                LocalDate s = start.plusDays(days * n);
                return new Period(n, s, s.plusDays(days - 1));
            }
            default: throw new IllegalArgumentException("Unknown budget period " + kind);
        }
    }

    /** The period containing {@code date}, or null before the first one starts. */
    public static Period at(String kind, LocalDate start, LocalDate firstEnd, LocalDate date) {
        if (date.isBefore(start)) return null;
        long guess;
        switch (kind) {
            case "WEEKLY": guess = ChronoUnit.WEEKS.between(start, date); break;
            case "MONTHLY": guess = ChronoUnit.MONTHS.between(start, date); break;
            case "QUARTERLY": guess = ChronoUnit.MONTHS.between(start, date) / 3; break;
            case "YEARLY": guess = ChronoUnit.YEARS.between(start, date); break;
            default: guess = ChronoUnit.DAYS.between(start, date) / (ChronoUnit.DAYS.between(start, nth(kind, start, firstEnd, 0).end) + 1);
        }
        if (guess > Integer.MAX_VALUE - 2) throw new IllegalArgumentException("Date is too far from the budget start");
        int n = (int) Math.max(0, guess);
        Period p = nth(kind, start, firstEnd, n);
        while (p.start.isAfter(date) && n > 0) p = nth(kind, start, firstEnd, --n);
        while (p.end.isBefore(date)) p = nth(kind, start, firstEnd, ++n);
        return p;
    }

    /** Is {@code date} the first day of one of the budget's periods? */
    public static boolean isStart(String kind, LocalDate start, LocalDate firstEnd, LocalDate date) {
        Period p = at(kind, start, firstEnd, date);
        return p != null && p.start.equals(date);
    }

    /** The last {@code count} periods up to and including the one containing {@code date}, oldest first. */
    public static List<Period> lastUpTo(String kind, LocalDate start, LocalDate firstEnd, LocalDate date, int count) {
        List<Period> out = new ArrayList<>();
        Period current = at(kind, start, firstEnd, date);
        if (current == null) return out;
        for (int n = Math.max(0, current.index - count + 1); n <= current.index; n++) out.add(nth(kind, start, firstEnd, n));
        return out;
    }
}
