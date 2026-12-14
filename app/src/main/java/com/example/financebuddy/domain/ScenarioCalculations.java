package com.example.financebuddy.domain;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.WeekFields;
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
    /** Enumerating from the anchor makes ONCE, weekly, monthly and custom counts stable across ranges. */
    public static List<LocalDate> occurrences(Schedule s, String frequency, int interval, LocalDate from, LocalDate to) {
        validate(s);
        if (from.isAfter(to) || to.isAfter(s.start.plusYears(5))) throw new IllegalArgumentException("Projection range must be within five years of the start");
        if (!Arrays.asList("ONCE", "DAILY", "WEEKLY", "MONTHLY", "CUSTOM").contains(frequency) || interval < 1 || interval > 366)
            throw new IllegalArgumentException("Choose a valid frequency and custom interval (1–366)");
        List<LocalDate> result = new ArrayList<>();
        int applicableIndex = 0, monthCount = 0;
        YearMonth month = null;
        String previousWeek = "", previousMonth = "";
        for (LocalDate date = s.start; !date.isAfter(to); date = date.plusDays(1)) {
            YearMonth currentMonth = YearMonth.from(date);
            if (!currentMonth.equals(month)) { month = currentMonth; monthCount = 0; }
            boolean eligible = s.dates.isEmpty() ? (s.weekdays & (1 << (date.getDayOfWeek().getValue() - 1))) != 0 : s.dates.contains(date);
            if (!eligible || (s.monthlyDays > 0 && monthCount >= s.monthlyDays)) continue;
            monthCount++;
            String week = date.get(WeekFields.ISO.weekBasedYear()) + ":" + date.get(WeekFields.ISO.weekOfWeekBasedYear());
            String monthKey = currentMonth.toString();
            boolean occurs;
            switch (frequency) {
                case "ONCE": occurs = applicableIndex == 0; break;
                case "WEEKLY": occurs = !week.equals(previousWeek); break;
                case "MONTHLY": occurs = !monthKey.equals(previousMonth); break;
                case "CUSTOM": occurs = applicableIndex % interval == 0; break;
                default: occurs = true;
            }
            previousWeek = week; previousMonth = monthKey; applicableIndex++;
            if (occurs && !date.isBefore(from)) result.add(date);
        }
        return result;
    }
    public static long project(long amount, int count) {
        if (amount < 0 || count < 0) throw new IllegalArgumentException("Amounts and counts must not be negative");
        return Math.multiplyExact(amount, count);
    }
    public static long remaining(long income, long expenses) { return Math.subtractExact(income, expenses); }
}
