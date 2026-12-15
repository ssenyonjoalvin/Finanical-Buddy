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

    /**
     * An income line of a plan. Case pairing (spec §4): BEST uses max, REALISTIC typical, WORST min, so each case's
     * net result pairs the matching income with the matching spending.
     */
    public static final class IncomeLine {
        public final String key, name, frequency;
        public final int byMonthDay;
        private final long[] amounts;
        public IncomeLine(String key, String name, String frequency, int byMonthDay, long min, long typical, long max) {
            if (min < 0 || min > typical || typical > max) throw new IllegalArgumentException("Use 0 ≤ lowest ≤ usual ≤ highest income");
            if (!"MONTHLY".equals(frequency) && !"WEEKLY".equals(frequency) && !"DAILY".equals(frequency)) throw new IllegalArgumentException("Income frequency");
            if (byMonthDay < 1 || byMonthDay > 31) throw new IllegalArgumentException("Pay day must be 1–31");
            this.key = key; this.name = name; this.frequency = frequency; this.byMonthDay = byMonthDay;
            amounts = new long[]{max, typical, min};
        }
        /** Indexed like {@link #CASES}: BEST → max, REALISTIC → typical, WORST → min. */
        public long amount(int caseIndex) { return amounts[caseIndex]; }
    }

    /**
     * How many times an income line is paid in the window.
     * MONTHLY: on {@code byMonthDay} of each month (31 → the month's last day). WEEKLY: every 7 days aligned to the plan
     * start, from the start on. DAILY: on the plan's planned days ({@code plannedDays}). Monthly pay counts from the
     * plan's first month, including a pay day earlier in that month, so a plan that starts mid-month still has its
     * month's income; months before the plan existed have none.
     */
    public static int paymentsIn(IncomeLine line, LocalDate planStart, DateRange window, int plannedDays) {
        switch (line.frequency) {
            case "DAILY": return plannedDays;
            case "WEEKLY": {
                long first = Math.max(0, Math.floorDiv(java.time.temporal.ChronoUnit.DAYS.between(planStart, window.start) + 6, 7));
                long last = Math.floorDiv(java.time.temporal.ChronoUnit.DAYS.between(planStart, window.end), 7);
                return (int) Math.max(0, last - first + 1);
            }
            default: {
                int count = 0;
                java.time.YearMonth from = java.time.YearMonth.from(window.start), firstMonth = java.time.YearMonth.from(planStart);
                for (java.time.YearMonth m = from.isBefore(firstMonth) ? firstMonth : from; !m.isAfter(java.time.YearMonth.from(window.end)); m = m.plusMonths(1)) {
                    LocalDate payday = m.atDay(Math.min(line.byMonthDay, m.lengthOfMonth()));
                    if (!payday.isBefore(window.start) && !payday.isAfter(window.end)) count++;
                }
                return count;
            }
        }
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
        /** Planned income per case (BEST = max, REALISTIC = typical, WORST = min). */
        public final long[] income = new long[3];
        /** Income line name → income per case, in line order. */
        public final Map<String, long[]> incomeByLine = new LinkedHashMap<>();
        /** Whether the plan has any income line at all (otherwise net results are not shown). */
        public boolean hasIncome;
        /** Income left after spending, per case: income[c] − totals[c]. */
        public long net(int caseIndex) { return Math.subtractExact(income[caseIndex], totals[caseIndex]); }
        /** The stress view (spec §4): lowest income against realistic spending. */
        public long stress() { return Math.subtractExact(income[2], totals[1]); }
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
        /** Income and income-left differences, per case (other − base). */
        public final long[] incomeDelta = new long[3], netDelta = new long[3];
        Comparison(Projection base, Projection other) { this.base = base; this.other = other; }
    }

    public static int caseIndex(String caseName) {
        for (int n = 0; n < CASES.length; n++) if (CASES[n].equals(caseName)) return n;
        throw new IllegalArgumentException("Choose an estimation type");
    }

    public static Projection project(String currency, ScenarioCalculations.Schedule schedule, List<Item> items, DateRange window) {
        return project(currency, schedule, items, Collections.emptyList(), window);
    }

    public static Projection project(String currency, ScenarioCalculations.Schedule schedule, List<Item> items, List<IncomeLine> incomes, DateRange window) {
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
        result.hasIncome = !incomes.isEmpty();
        for (IncomeLine line : incomes) {
            int count = paymentsIn(line, schedule.start, window, result.applicableDays);
            long[] byLine = result.incomeByLine.computeIfAbsent(line.name, k -> new long[3]);
            for (int c = 0; c < 3; c++) {
                long amount = Math.multiplyExact(line.amount(c), (long) count);
                result.income[c] = Math.addExact(result.income[c], amount);
                byLine[c] = Math.addExact(byLine[c], amount);
            }
        }
        return result;
    }

    /** Adds an amount that is the same in every case (a one-off purchase, a loan installment) as spending. */
    static void addFixed(Projection p, String category, long amount) {
        long[] row = p.byCategory.computeIfAbsent(category, k -> new long[3]);
        for (int c = 0; c < 3; c++) { p.totals[c] = Math.addExact(p.totals[c], amount); row[c] = Math.addExact(row[c], amount); }
    }

    /** Both projections must share currency and window; amounts in different currencies are never combined. */
    public static Comparison compare(Projection base, Projection other) {
        if (!base.currency.equals(other.currency))
            throw new IllegalArgumentException("Scenarios in different currencies cannot be compared directly");
        if (!base.window.start.equals(other.window.start) || !base.window.end.equals(other.window.end))
            throw new IllegalArgumentException("Compare scenarios over the same dates");
        Comparison result = new Comparison(base, other);
        for (int c = 0; c < 3; c++) {
            result.delta[c] = Math.subtractExact(other.totals[c], base.totals[c]);
            result.incomeDelta[c] = Math.subtractExact(other.income[c], base.income[c]);
            result.netDelta[c] = Math.subtractExact(other.net(c), base.net(c));
        }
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
