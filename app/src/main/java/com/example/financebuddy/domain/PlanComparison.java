package com.example.financebuddy.domain;

import com.example.financebuddy.domain.FinanceMath.DateRange;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * Side-by-side comparison of 2–4 plans (stage 3.4, spec §6): one currency, one window, one case, and a chosen
 * reference column that every Δ is measured against. Amounts in different currencies are never combined.
 */
public final class PlanComparison {
    public enum Kind { MONEY, DELTA, COUNT }

    public static final class Row {
        public final String label;
        public final Kind kind;
        public final long[] values;
        Row(String label, Kind kind, long[] values) { this.label = label; this.kind = kind; this.values = values; }
    }

    public final String currency;
    public final DateRange window;
    public final int caseIndex, reference;
    public final List<String> names;
    public final List<Row> rows;
    /** With a starting balance: the day each plan's balance is lowest (from today to the window's end); else empty. */
    public final List<LocalDate> lowestDates;

    private PlanComparison(String currency, DateRange window, int caseIndex, int reference, List<String> names, List<Row> rows, List<LocalDate> lowestDates) {
        this.currency = currency; this.window = window; this.caseIndex = caseIndex; this.reference = reference;
        this.names = Collections.unmodifiableList(names); this.rows = Collections.unmodifiableList(rows);
        this.lowestDates = Collections.unmodifiableList(lowestDates);
    }

    /** Today's liquid balance and real obligations, for the "Lowest balance" row. */
    public static final class Cash {
        final long opening; final LocalDate today; final List<CashFlow.Event> obligations;
        public Cash(long opening, LocalDate today, List<CashFlow.Event> obligations) { this.opening = opening; this.today = today; this.obligations = obligations; }
    }

    /** Names the plans whose currency differs from {@code currency}, for the "hidden" note. */
    public static List<Integer> sameCurrency(List<WhatIf.Plan> plans, String currency) {
        List<Integer> keep = new ArrayList<>();
        for (int n = 0; n < plans.size(); n++) if (plans.get(n).currency.equals(currency)) keep.add(n);
        return keep;
    }

    public static PlanComparison of(List<String> names, List<WhatIf.Plan> plans, DateRange window, int caseIndex, int reference) {
        return of(names, plans, window, caseIndex, reference, null);
    }
    public static PlanComparison of(List<String> names, List<WhatIf.Plan> plans, DateRange window, int caseIndex, int reference, Cash cash) {
        if (plans.size() < 2 || plans.size() > 4 || names.size() != plans.size()) throw new IllegalArgumentException("Compare 2 to 4 plans");
        if (reference < 0 || reference >= plans.size()) throw new IllegalArgumentException("Choose the plan to compare against");
        if (caseIndex < 0 || caseIndex > 2) throw new IllegalArgumentException("Choose an estimation type");
        String currency = plans.get(0).currency;
        for (WhatIf.Plan p : plans)
            if (!p.currency.equals(currency)) throw new IllegalArgumentException("Plans in different currencies cannot be compared directly");
        int count = plans.size();
        ScenarioEngine.Projection[] projections = new ScenarioEngine.Projection[count];
        for (int n = 0; n < count; n++) projections[n] = WhatIf.project(plans.get(n), window);   // the same window for every column

        List<Row> rows = new ArrayList<>();
        long[] totals = new long[count], deltas = new long[count];
        for (int n = 0; n < count; n++) totals[n] = projections[n].totals[caseIndex];
        for (int n = 0; n < count; n++) deltas[n] = Math.subtractExact(totals[n], totals[reference]);
        rows.add(new Row("Total spending", Kind.MONEY, totals));
        rows.add(new Row("Δ vs " + names.get(reference), Kind.DELTA, deltas));
        Set<String> categories = new LinkedHashSet<>();
        for (ScenarioEngine.Projection p : projections) categories.addAll(p.byCategory.keySet());
        for (String category : categories) {
            long[] values = new long[count];
            for (int n = 0; n < count; n++) { long[] c = projections[n].byCategory.get(category); values[n] = c == null ? 0 : c[caseIndex]; }
            rows.add(new Row(category, Kind.MONEY, values));
        }
        long[] days = new long[count];
        for (int n = 0; n < count; n++) days[n] = projections[n].applicableDays;
        rows.add(new Row("Planned days", Kind.COUNT, days));
        boolean anyIncome = false;
        for (ScenarioEngine.Projection p : projections) anyIncome |= p.hasIncome;
        if (anyIncome) {
            long[] income = new long[count], left = new long[count], leftDelta = new long[count];
            for (int n = 0; n < count; n++) { income[n] = projections[n].income[caseIndex]; left[n] = projections[n].net(caseIndex); }
            for (int n = 0; n < count; n++) leftDelta[n] = Math.subtractExact(left[n], left[reference]);
            rows.add(new Row("Income", Kind.MONEY, income));
            rows.add(new Row("Income left", Kind.MONEY, left));
            rows.add(new Row("Income left · Δ vs " + names.get(reference), Kind.DELTA, leftDelta));
        }
        List<LocalDate> lowestDates = new ArrayList<>();
        if (cash != null) {
            LocalDate from = cash.today.isAfter(window.start) ? cash.today : window.start;
            if (!from.isAfter(window.end)) {   // the past has no forecast balance
                long[] lowest = new long[count];
                for (int n = 0; n < count; n++) {
                    CashFlow.Day low = CashFlow.timeline(plans.get(n), caseIndex, cash.opening, new DateRange(from, window.end), cash.obligations).lowest();
                    lowest[n] = low.balance; lowestDates.add(low.date);
                }
                rows.add(new Row("Lowest balance", Kind.MONEY, lowest));
            }
        }
        return new PlanComparison(currency, window, caseIndex, reference, new ArrayList<>(names), rows, lowestDates);
    }

    /** Words, not colour alone (spec §6): "+84,000 higher", "−66,000 lower", "same". */
    public static String deltaWords(long delta, String formatted) {
        return delta == 0 ? "same" : (delta > 0 ? "+" : "−") + formatted + (delta > 0 ? " higher ▲" : " lower ▼");
    }

    /** CSV export: amounts as plain decimal numbers in the currency's units (negatives stay numeric). */
    public String toCsv() {
        StringBuilder out = new StringBuilder();
        Csv.row(out, "FinanceBuddy plan comparison");
        Csv.row(out, "Currency", currency, "Window", window.start + " to " + window.end, "Case", ScenarioEngine.CASES[caseIndex]);
        List<String> header = new ArrayList<>(); header.add("");
        header.addAll(names);
        Csv.row(out, header.toArray(new String[0]));
        int scale = FinanceMath.precision(currency);
        for (Row row : rows) {
            String[] cells = new String[names.size() + 1];
            cells[0] = row.label;
            for (int n = 0; n < names.size(); n++)
                cells[n + 1] = row.kind == Kind.COUNT ? String.valueOf(row.values[n]) : BigDecimal.valueOf(row.values[n], scale).toPlainString();
            Csv.row(out, cells);
        }
        if (!lowestDates.isEmpty()) {
            String[] cells = new String[names.size() + 1]; cells[0] = "Lowest balance date";
            for (int n = 0; n < names.size(); n++) cells[n + 1] = lowestDates.get(n).toString();
            Csv.row(out, cells);
        }
        return out.toString();
    }
}
