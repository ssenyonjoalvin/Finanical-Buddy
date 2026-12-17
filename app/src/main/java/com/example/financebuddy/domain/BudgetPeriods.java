package com.example.financebuddy.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * Phase 4.6: the periods of a repeating budget. They follow the calendar: a monthly budget started on 17 December
 * runs 17–31 December, then 1–31 January, 1–28 February…; weekly periods run Monday to Sunday, quarterly and yearly
 * ones follow calendar quarters and years. Only the first period can be short. A CUSTOM budget repeats by its own
 * length (end − start + 1 days). Periods are back to back with no gaps or overlaps.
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
        LocalDate unitStart, unitEnd;
        switch (kind) {
            case "WEEKLY": {
                LocalDate monday = start.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).plusWeeks(n);
                unitStart = monday; unitEnd = monday.plusDays(6); break;
            }
            case "MONTHLY": { java.time.YearMonth m = java.time.YearMonth.from(start).plusMonths(n); unitStart = m.atDay(1); unitEnd = m.atEndOfMonth(); break; }
            case "QUARTERLY": {
                java.time.YearMonth q = java.time.YearMonth.of(start.getYear(), (start.getMonthValue() - 1) / 3 * 3 + 1).plusMonths(3L * n);
                unitStart = q.atDay(1); unitEnd = q.plusMonths(2).atEndOfMonth(); break;
            }
            case "YEARLY": { int y = Math.addExact(start.getYear(), n); unitStart = LocalDate.of(y, 1, 1); unitEnd = LocalDate.of(y, 12, 31); break; }
            case "CUSTOM": {
                if (firstEnd.isBefore(start)) throw new IllegalArgumentException("Budget end must not be before its start");
                long days = ChronoUnit.DAYS.between(start, firstEnd) + 1;
                LocalDate s = start.plusDays(days * n);
                return new Period(n, s, s.plusDays(days - 1));
            }
            default: throw new IllegalArgumentException("Unknown budget period " + kind);
        }
        return new Period(n, n == 0 ? start : unitStart, unitEnd);   // only the first period may start mid-unit
    }

    /** The period containing {@code date}, or null before the first one starts. */
    public static Period at(String kind, LocalDate start, LocalDate firstEnd, LocalDate date) {
        if (date.isBefore(start)) return null;
        long guess;
        switch (kind) {
            case "WEEKLY": guess = ChronoUnit.WEEKS.between(nth(kind, start, firstEnd, 0).end.minusDays(6), date); break;
            case "MONTHLY": guess = ChronoUnit.MONTHS.between(java.time.YearMonth.from(start), java.time.YearMonth.from(date)); break;
            case "QUARTERLY": guess = ChronoUnit.MONTHS.between(java.time.YearMonth.from(start), java.time.YearMonth.from(date)) / 3; break;
            case "YEARLY": guess = (long) date.getYear() - start.getYear(); break;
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
