package com.example.financebuddy.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * S7: the budget a scenario would become, before anything is saved. Categories that differ only in case or
 * spacing are merged (first spelling wins, with a warning), zero rows are dropped, optional savings and debt
 * reserves are added, and what is left of the planned income is shown as unallocated.
 */
public final class BudgetProposal {
    public static final String SAVINGS = "Savings reserve", DEBT = "Debt reserve";

    public static final class Line {
        public final String category;
        public final long amount;
        /** Share of planned income, e.g. "2.8%"; "—" when there is no income. */
        public final String percent;
        Line(String category, long amount, String percent) { this.category = category; this.amount = amount; this.percent = percent; }
    }

    public final List<Line> lines = new ArrayList<>();
    public final List<String> warnings = new ArrayList<>();
    public final long income, spending, reserves, unallocated;

    private BudgetProposal(long income, long spending, long reserves) {
        this.income = income; this.spending = spending; this.reserves = reserves;
        this.unallocated = Math.subtractExact(income, Math.addExact(spending, reserves));
    }

    /** True when income covers every allocation and reserve. */
    public boolean fits() { return unallocated >= 0; }

    /**
     * @param byCategory category → amount for the chosen case, in plan order
     * @param income planned income for the budget dates (≥ 0)
     */
    public static BudgetProposal of(Map<String, Long> byCategory, long income, long savingsReserve, long debtReserve) {
        if (income < 0 || savingsReserve < 0 || debtReserve < 0) throw new IllegalArgumentException("Income and reserves must not be negative");
        Map<String, String> spelling = new LinkedHashMap<>();
        Map<String, Long> merged = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>();
        for (Map.Entry<String, Long> e : byCategory.entrySet()) {
            String name = e.getKey().trim().replaceAll("\\s+", " ");
            if (name.isEmpty()) name = "Uncategorized";
            String key = name.toLowerCase(Locale.ROOT);
            String first = spelling.get(key);
            if (first == null) spelling.put(key, name);
            else if (!first.equals(name)) warnings.add("Category \"" + name + "\" merged with \"" + first + "\"");
            merged.merge(key, e.getValue(), Math::addExact);
        }
        long spending = 0;
        for (long v : merged.values()) spending = Math.addExact(spending, v);
        BudgetProposal p = new BudgetProposal(income, spending, Math.addExact(savingsReserve, debtReserve));
        p.warnings.addAll(warnings);
        for (Map.Entry<String, Long> e : merged.entrySet())
            if (e.getValue() != 0) p.lines.add(new Line(spelling.get(e.getKey()), e.getValue(), percent(e.getValue(), income)));
        if (savingsReserve > 0) p.lines.add(new Line(SAVINGS, savingsReserve, percent(savingsReserve, income)));
        if (debtReserve > 0) p.lines.add(new Line(DEBT, debtReserve, percent(debtReserve, income)));
        for (Line l : new ArrayList<>(p.lines))
            if ((l.category.equalsIgnoreCase(SAVINGS) || l.category.equalsIgnoreCase(DEBT)) && countNamed(p.lines, l.category) > 1)
                throw new IllegalArgumentException("A plan category is already called \"" + l.category + "\"; rename it or leave that reserve empty");
        return p;
    }

    private static int countNamed(List<Line> lines, String name) { int n = 0; for (Line l : lines) if (l.category.equalsIgnoreCase(name)) n++; return n; }

    /** Half-up to one decimal place. */
    static String percent(long amount, long income) {
        if (income <= 0) return "—";
        return BigDecimal.valueOf(amount).multiply(BigDecimal.valueOf(100)).divide(BigDecimal.valueOf(income), 1, RoundingMode.HALF_UP).toPlainString() + "%";
    }
}
