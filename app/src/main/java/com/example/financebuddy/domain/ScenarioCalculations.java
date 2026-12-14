package com.example.financebuddy.domain;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Exact, currency-neutral arithmetic. Callers keep currencies separate. No historical values are invented. */
public final class ScenarioCalculations {
    private ScenarioCalculations() {}
    public static final class Schedule {
        public LocalDate start;
        public int weekdays = 127, monthlyDays;
        public Set<LocalDate> dates = new TreeSet<>();
    }
    public static void validate(Schedule s) {
        if (s.start == null || s.weekdays < 0 || s.weekdays > 127 || s.monthlyDays < 0 || s.monthlyDays > 31)
            throw new IllegalArgumentException("Check start date, selected days and monthly day limit (0–31)");
        if (s.weekdays == 0 && s.dates.isEmpty()) throw new IllegalArgumentException("Select at least one day");
        for (LocalDate day : s.dates) if (day.isBefore(s.start))
            throw new IllegalArgumentException("Custom dates must be on or after the start date");
    }
    /**
     * Dates on which an item occurs within [from, to] (inclusive). Only the window is scanned, so plans of any
     * age and windows of any length work (no five-year limit).
     * <ul>
     * <li>ONCE: the first applicable day on or after the start.</li>
     * <li>DAILY: every applicable day, at most {@code monthlyDays} per calendar month when that cap is set.</li>
     * <li>WEEKLY: the first applicable day, then every 7 days from it (not "first day of each ISO week", which
     *     counted twice in a window that crossed two weeks).</li>
     * <li>MONTHLY: the first applicable day of each calendar month (stable across windows; a chosen day of the
     *     month comes with the v5 schema).</li>
     * <li>CUSTOM: every N-th applicable day, counted from the first.</li>
     * </ul>
     * The monthly cap limits DAILY items only; it never turns weekly or custom items into something else.
     * With explicit custom dates, those dates replace the weekday selection and the same rules apply to the list.
     */
    public static List<LocalDate> occurrences(Schedule s, String frequency, int interval, LocalDate from, LocalDate to) {
        validate(s);
        if (from == null || to == null || from.isAfter(to)) throw new IllegalArgumentException("The projection end must not be before its start");
        if (!Arrays.asList("ONCE", "DAILY", "WEEKLY", "MONTHLY", "CUSTOM").contains(frequency) || interval < 1 || interval > 366)
            throw new IllegalArgumentException("Choose a valid frequency and custom interval (1–366)");
        List<LocalDate> result = new ArrayList<>();
        if (to.isBefore(s.start)) return result;
        if (!s.dates.isEmpty()) return explicitDates(s, frequency, interval, from, to);
        LocalDate first = nextApplicable(s, s.start);
        if (first.isAfter(to)) return result;
        LocalDate low = from.isBefore(first) ? first : from;
        switch (frequency) {
            case "ONCE":
                if (!first.isBefore(from)) result.add(first);
                break;
            case "WEEKLY": {
                long weeks = (ChronoUnit.DAYS.between(first, low) + 6) / 7;   // ceiling: first date on/after low
                for (LocalDate d = first.plusWeeks(weeks); !d.isAfter(to); d = d.plusWeeks(1)) result.add(d);
                break;
            }
            case "MONTHLY":
                for (YearMonth m = YearMonth.from(low); !m.isAfter(YearMonth.from(to)); m = m.plusMonths(1)) {
                    LocalDate monthStart = m.atDay(1);
                    LocalDate d = nextApplicable(s, monthStart.isBefore(s.start) ? s.start : monthStart);
                    if (YearMonth.from(d).equals(m) && !d.isBefore(low) && !d.isAfter(to)) result.add(d);
                }
                break;
            case "CUSTOM": {
                long index = countApplicable(s, first, low.minusDays(1));
                for (LocalDate d = low; !d.isAfter(to); d = d.plusDays(1)) {
                    if (!applicable(s, d)) continue;
                    if (index % interval == 0) result.add(d);
                    index++;
                }
                break;
            }
            default: { // DAILY: begin at the start of low's month so the monthly cap sees the days before the window
                LocalDate monthStart = low.withDayOfMonth(1);
                LocalDate d = monthStart.isBefore(s.start) ? s.start : monthStart;
                YearMonth month = null; int used = 0;
                for (; !d.isAfter(to); d = d.plusDays(1)) {
                    YearMonth current = YearMonth.from(d);
                    if (!current.equals(month)) { month = current; used = 0; }
                    if (!applicable(s, d) || (s.monthlyDays > 0 && used >= s.monthlyDays)) continue;
                    used++;
                    if (!d.isBefore(low)) result.add(d);
                }
            }
        }
        return result;
    }

    private static List<LocalDate> explicitDates(Schedule s, String frequency, int interval, LocalDate from, LocalDate to) {
        List<LocalDate> result = new ArrayList<>();
        LocalDate previous = null; YearMonth month = null; int used = 0, index = 0;
        for (LocalDate d : s.dates) {               // TreeSet: sorted, no duplicates, all on/after start
            if (d.isAfter(to)) break;
            YearMonth current = YearMonth.from(d);
            boolean newMonth = !current.equals(month);
            if (newMonth) { month = current; used = 0; }
            boolean occurs;
            switch (frequency) {
                case "ONCE": occurs = index == 0; break;
                case "WEEKLY": occurs = previous == null || !d.isBefore(previous.plusDays(7)); break;
                case "MONTHLY": occurs = newMonth; break;
                case "CUSTOM": occurs = index % interval == 0; break;
                default:
                    occurs = s.monthlyDays == 0 || used < s.monthlyDays;
                    if (occurs) used++;
            }
            index++;
            if (occurs) previous = d;
            if (occurs && !d.isBefore(from)) result.add(d);
        }
        return result;
    }

    private static boolean applicable(Schedule s, LocalDate d) {
        return (s.weekdays & (1 << (d.getDayOfWeek().getValue() - 1))) != 0;
    }

    /** First applicable day on or after {@code d}; always within 6 days because at least one weekday is selected. */
    private static LocalDate nextApplicable(Schedule s, LocalDate d) {
        while (!applicable(s, d)) d = d.plusDays(1);
        return d;
    }

    /** Applicable days in [a, b] (0 when b is before a), in O(1) weeks plus at most 6 single days. */
    static long countApplicable(Schedule s, LocalDate a, LocalDate b) {
        if (b.isBefore(a)) return 0;
        long days = ChronoUnit.DAYS.between(a, b) + 1, fullWeeks = days / 7;
        long count = fullWeeks * Integer.bitCount(s.weekdays);
        for (LocalDate d = a.plusDays(fullWeeks * 7); !d.isAfter(b); d = d.plusDays(1)) if (applicable(s, d)) count++;
        return count;
    }

    public static long project(long amount, int count) {
        if (amount < 0 || count < 0) throw new IllegalArgumentException("Amounts and counts must not be negative");
        return Math.multiplyExact(amount, count);
    }
    public static long remaining(long income, long expenses) { return Math.subtractExact(income, expenses); }
}
