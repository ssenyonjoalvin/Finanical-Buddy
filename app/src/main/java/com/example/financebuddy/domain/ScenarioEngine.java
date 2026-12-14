package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/**
 * Pure scenario maths (no Android, no database): Total = Σ amount(case) × occurrences in the window.
 * Integer minor units with checked arithmetic throughout; overflow raises ArithmeticException.
 * One engine serves the detail screen, the comparison, saved versions and the proposed budget, so the
 * numbers on every screen agree.
 */
public final class ScenarioEngine {
    private ScenarioEngine() {}

    public static final String[] CASES = {"BEST", "REALISTIC", "WORST"};

    /** An expense line as the engine sees it. */
    public static final class Item {
        public final String name, category, frequency;
        public final int interval;
        private final long[] amounts;
        public Item(String name, String category, String frequency, int interval, long best, long realistic, long worst) {
            if (best < 0 || realistic < 0 || worst < 0) throw new IllegalArgumentException("Estimates must not be negative");
            this.name = name; this.category = category; this.frequency = frequency; this.interval = interval;
            amounts = new long[]{best, realistic, worst};
        }
        public long amount(int caseIndex) { return amounts[caseIndex]; }
    }

    /** Totals of one scenario over one window, for each case. */
    public static final class Projection {
        public final String currency;
        public final DateRange window;
        /** Applicable (planned) days in the window, after the monthly cap. */
        public final int applicableDays;
        /** Indexed like {@link #CASES}. */
        public final long[] totals = new long[3];
        /** Category → totals per case, in item order. */
        public final Map<String, long[]> byCategory = new LinkedHashMap<>();
        Projection(String currency, DateRange window, int applicableDays) {
            this.currency = currency; this.window = window; this.applicableDays = applicableDays;
        }
        public long total(String caseName) { return totals[caseIndex(caseName)]; }
    }

    public static final class Comparison {
        public final Projection base, other;
        /** other − base, per case. Negative means the other scenario spends less. */
        public final long[] delta = new long[3];
        /** Category → (other − base) per case; categories from both sides. */
        public final Map<String, long[]> categoryDelta = new LinkedHashMap<>();
        Comparison(Projection base, Projection other) { this.base = base; this.other = other; }
    }

    public static int caseIndex(String caseName) {
        for (int n = 0; n < CASES.length; n++) if (CASES[n].equals(caseName)) return n;
        throw new IllegalArgumentException("Choose an estimation type");
    }

    public static Projection project(String currency, ScenarioCalculations.Schedule schedule, List<Item> items, DateRange window) {
        Projection result = new Projection(currency, window,
                ScenarioCalculations.occurrences(schedule, "DAILY", 1, window.start, window.end).size());
        Map<String, Integer> counts = new HashMap<>();   // items sharing a frequency share one date calculation
        for (Item item : items) {
            String key = item.frequency + "/" + item.interval;
            Integer count = counts.get(key);
            if (count == null) {
                count = ScenarioCalculations.occurrences(schedule, item.frequency, item.interval, window.start, window.end).size();
                counts.put(key, count);
            }
            long[] category = result.byCategory.computeIfAbsent(item.category, k -> new long[3]);
            for (int c = 0; c < 3; c++) {
                long amount = ScenarioCalculations.project(item.amount(c), count);
                result.totals[c] = Math.addExact(result.totals[c], amount);
                category[c] = Math.addExact(category[c], amount);
            }
        }
        return result;
    }

    /** Both projections must share currency and window; amounts in different currencies are never combined. */
    public static Comparison compare(Projection base, Projection other) {
        if (!base.currency.equals(other.currency))
            throw new IllegalArgumentException("Scenarios in different currencies cannot be compared directly");
        if (!base.window.start.equals(other.window.start) || !base.window.end.equals(other.window.end))
            throw new IllegalArgumentException("Compare scenarios over the same dates");
        Comparison result = new Comparison(base, other);
        for (int c = 0; c < 3; c++) result.delta[c] = Math.subtractExact(other.totals[c], base.totals[c]);
        Set<String> categories = new LinkedHashSet<>(base.byCategory.keySet());
        categories.addAll(other.byCategory.keySet());
        for (String category : categories) {
            long[] a = base.byCategory.getOrDefault(category, new long[3]), b = other.byCategory.getOrDefault(category, new long[3]);
            long[] d = new long[3];
            for (int c = 0; c < 3; c++) d[c] = Math.subtractExact(b[c], a[c]);
            result.categoryDelta.put(category, d);
        }
        return result;
    }

    /** Category allocations for a budget created from one case of a projection (estimates only; no transactions). */
    public static LinkedHashMap<String, Long> toProposedBudget(Projection projection, String caseName) {
        int c = caseIndex(caseName);
        LinkedHashMap<String, Long> result = new LinkedHashMap<>();
        for (Map.Entry<String, long[]> entry : projection.byCategory.entrySet()) result.put(entry.getKey(), entry.getValue()[c]);
        return result;
    }

    /** Planned income minus planned spending for the same window. */
    public static long remaining(long income, long spending) { return Math.subtractExact(income, spending); }

    /** A total spread evenly over months, rounded half-up to whole minor units (e.g. year ÷ 12). */
    public static long perMonth(long total, int months) {
        if (months < 1) throw new IllegalArgumentException("months");
        return BigDecimal.valueOf(total).divide(BigDecimal.valueOf(months), 0, RoundingMode.HALF_UP).longValueExact();
    }

    /** Whether the window contains any planned date at all (false when it ends before the plan starts). */
    public static boolean startsBy(ScenarioCalculations.Schedule schedule, DateRange window) {
        return !window.end.isBefore(schedule.start);
    }

    /** Convenience for one-day checks such as the daily checklist. */
    public static boolean occursOn(ScenarioCalculations.Schedule schedule, String frequency, int interval, LocalDate day) {
        return !ScenarioCalculations.occurrences(schedule, frequency, interval, day, day).isEmpty();
    }
}
