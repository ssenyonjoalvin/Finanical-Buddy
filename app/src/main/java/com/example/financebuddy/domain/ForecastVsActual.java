package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import java.time.LocalDate;
import java.util.*;

/**
 * Planned vs actual for one plan and one period (stage 3.6, spec §9.4): per category, what the plan expected
 * on the days that have passed, what was paid, and on how many planned days the payment ran over.
 * Categories match case-insensitively; a payment in a category the plan does not have gets its own line.
 */
public final class ForecastVsActual {
    public static final class Actual {
        public final LocalDate date; public final String category; public final long amount;
        public Actual(LocalDate date, String category, long amount) { this.date = date; this.category = category; this.amount = amount; }
    }
    public static final class Line {
        public final String category; public final long planned, actual; public final int plannedDays, daysOver;
        Line(String category, long planned, long actual, int plannedDays, int daysOver) {
            this.category = category; this.planned = planned; this.actual = actual; this.plannedDays = plannedDays; this.daysOver = daysOver;
        }
        public long difference() { return Math.subtractExact(actual, planned); }
    }

    public final DateRange window;
    public final List<Line> lines;
    public final long planned, actual;
    private ForecastVsActual(DateRange window, List<Line> lines, long planned, long actual) {
        this.window = window; this.lines = Collections.unmodifiableList(lines); this.planned = planned; this.actual = actual;
    }
    public long difference() { return Math.subtractExact(actual, planned); }

    /** {@code window} should end today at the latest: the future has no actuals to compare with. */
    public static ForecastVsActual of(WhatIf.Plan plan, int caseIndex, DateRange window, List<Actual> actuals) {
        Map<String, String> names = new LinkedHashMap<>();                       // lower-case key → name shown
        Map<String, Map<LocalDate, Long>> plannedByDay = new HashMap<>(), actualByDay = new HashMap<>();
        ScenarioCalculations.Schedule schedule = plan.schedule();
        for (WhatIf.Item item : plan.items) {
            String key = key(item.category); names.putIfAbsent(key, item.category.trim());
            Map<LocalDate, Long> days = plannedByDay.computeIfAbsent(key, k -> new HashMap<>());
            long amount = item.amount(caseIndex);
            if (amount == 0) continue;
            for (LocalDate d : ScenarioCalculations.occurrences(schedule, item.frequency, item.interval, window.start, window.end))
                days.merge(d, amount, Math::addExact);
        }
        for (Actual a : actuals) {
            if (!window.contains(a.date)) continue;
            String key = key(a.category); names.putIfAbsent(key, a.category.trim());
            actualByDay.computeIfAbsent(key, k -> new HashMap<>()).merge(a.date, a.amount, Math::addExact);
        }
        List<Line> lines = new ArrayList<>();
        long plannedTotal = 0, actualTotal = 0;
        for (Map.Entry<String, String> e : names.entrySet()) {
            Map<LocalDate, Long> p = plannedByDay.getOrDefault(e.getKey(), Collections.emptyMap()), a = actualByDay.getOrDefault(e.getKey(), Collections.emptyMap());
            long planned = 0, actual = 0; int plannedDays = 0, over = 0;
            for (Map.Entry<LocalDate, Long> day : p.entrySet()) {
                planned = Math.addExact(planned, day.getValue()); plannedDays++;
                if (a.getOrDefault(day.getKey(), 0L) > day.getValue()) over++;
            }
            for (long v : a.values()) actual = Math.addExact(actual, v);
            if (planned == 0 && actual == 0) continue;
            lines.add(new Line(e.getValue(), planned, actual, plannedDays, over));
            plannedTotal = Math.addExact(plannedTotal, planned); actualTotal = Math.addExact(actualTotal, actual);
        }
        return new ForecastVsActual(window, lines, plannedTotal, actualTotal);
    }

    /** The category that ran over on the most planned days, or null. */
    public Line mostOver() {
        Line worst = null;
        for (Line l : lines) if (l.daysOver > 0 && (worst == null || l.daysOver > worst.daysOver)) worst = l;
        return worst;
    }

    private static String key(String category) { return category.trim().toLowerCase(Locale.ROOT); }
}
