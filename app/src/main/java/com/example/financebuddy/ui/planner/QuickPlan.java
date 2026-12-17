package com.example.financebuddy.ui.planner;

import com.example.financebuddy.data.entity.LedgerTransaction;
import com.example.financebuddy.data.entity.ScenarioItem;
import com.example.financebuddy.domain.FinanceMath;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/** S2 quick create, plain Java: inline rows → items, and "my last 30 days" suggestions. */
public final class QuickPlan {
    private QuickPlan() {}

    /** One inline row as typed. Amount strings may be empty; only realistic is required. */
    public static final class Row {
        public String category = "", name = "", best = "", realistic = "", worst = "", frequency = "DAILY";
        public Row() {}
        public Row(String category, String name, String best, String realistic, String worst, String frequency) {
            this.category = category; this.name = name; this.best = best; this.realistic = realistic; this.worst = worst; this.frequency = frequency;
        }
        public boolean blank() { return category.trim().isEmpty() && name.trim().isEmpty() && best.trim().isEmpty() && realistic.trim().isEmpty() && worst.trim().isEmpty(); }
    }

    /**
     * Rows → unsaved items, in order. Blank rows are dropped. Best and worst default to realistic; a missing
     * category or name borrows the other one. Throws IllegalArgumentException naming the row (1-based) at fault.
     */
    public static List<ScenarioItem> items(List<Row> rows, String currency) {
        List<ScenarioItem> result = new ArrayList<>();
        int n = 0;
        for (Row r : rows) {
            n++;
            if (r.blank()) continue;
            String where = "Row " + n + ": ";
            ScenarioItem i = new ScenarioItem();
            i.category = r.category.trim(); i.name = r.name.trim();
            if (i.category.isEmpty()) i.category = i.name;
            if (i.name.isEmpty()) i.name = i.category;
            if (i.name.isEmpty()) throw new IllegalArgumentException(where + "enter a category or a name");
            if (r.realistic.trim().isEmpty()) throw new IllegalArgumentException(where + "enter the realistic amount");
            i.realisticMinor = amount(r.realistic, currency, where);
            i.bestMinor = r.best.trim().isEmpty() ? i.realisticMinor : amount(r.best, currency, where);
            i.worstMinor = r.worst.trim().isEmpty() ? i.realisticMinor : amount(r.worst, currency, where);
            if (i.bestMinor > i.realisticMinor || i.realisticMinor > i.worstMinor) throw new IllegalArgumentException(where + "use best ≤ realistic ≤ worst");
            i.frequency = r.frequency;
            result.add(i);
        }
        return result;
    }

    private static long amount(String text, String currency, String where) {
        try {
            long value = FinanceMath.parseMoney(text.replace(",", ""), currency);
            if (value < 0) throw new IllegalArgumentException(where + "amounts must not be negative");
            return value;
        } catch (NumberFormatException | ArithmeticException e) {
            throw new IllegalArgumentException(where + "check the amount \"" + text.trim() + "\"");
        }
    }

    /** Rows copied from an existing plan's items (amounts as plain numbers for editing). */
    public static List<Row> copy(List<ScenarioItem> items, String currency) {
        List<Row> rows = new ArrayList<>();
        for (ScenarioItem i : items) rows.add(new Row(i.category, i.name, plain(i.bestMinor, currency), plain(i.realisticMinor, currency), plain(i.worstMinor, currency), i.frequency));
        return rows;
    }
    public static String plain(long minor, String currency) { return BigDecimal.valueOf(minor, FinanceMath.precision(currency)).toPlainString(); }

    /** A row proposed from recorded expenses; the user accepts each one. */
    public static final class Suggestion {
        public final String name, category, frequency;
        public final int count;
        public final long best, realistic, worst, total;
        Suggestion(String name, String category, String frequency, int count, long best, long realistic, long worst, long total) {
            this.name = name; this.category = category; this.frequency = frequency; this.count = count;
            this.best = best; this.realistic = realistic; this.worst = worst; this.total = total;
        }
        public Row row(String currency) { return new Row(category, name, plain(best, currency), plain(realistic, currency), plain(worst, currency), frequency); }
    }

    /**
     * Posted expenses in this currency over the 30 days ending today, grouped by description (case and spaces
     * ignored; no description → the category). Per group: smallest, average (half-up) and largest amount as
     * best / realistic / worst, and a frequency guess from how often it happened: 12+ times → every planned
     * day, 3+ → weekly, otherwise monthly. Largest total first, at most {@code max}.
     */
    public static List<Suggestion> fromHistory(List<LedgerTransaction> expenses, String currency, LocalDate today, int max) {
        LocalDate from = today.minusDays(29);
        Map<String, List<LedgerTransaction>> groups = new LinkedHashMap<>();
        for (LedgerTransaction t : expenses) {
            if (!"POSTED".equals(t.status) || !currency.equals(t.currency) || t.amountMinor <= 0) continue;
            LocalDate d;
            try { d = LocalDate.parse(t.date); } catch (RuntimeException e) { continue; }
            if (d.isBefore(from) || d.isAfter(today)) continue;
            String label = label(t);
            groups.computeIfAbsent(label.toLowerCase(Locale.ROOT).replaceAll("\\s+", " "), k -> new ArrayList<>()).add(t);
        }
        List<Suggestion> result = new ArrayList<>();
        for (List<LedgerTransaction> g : groups.values()) {
            long min = Long.MAX_VALUE, maxAmount = 0, total = 0;
            Map<String, Integer> categories = new HashMap<>();
            for (LedgerTransaction t : g) {
                min = Math.min(min, t.amountMinor); maxAmount = Math.max(maxAmount, t.amountMinor); total = Math.addExact(total, t.amountMinor);
                String c = t.categoryNameSnapshot.trim();
                if (!c.isEmpty()) categories.merge(c, 1, Integer::sum);
            }
            long average = BigDecimal.valueOf(total).divide(BigDecimal.valueOf(g.size()), 0, RoundingMode.HALF_UP).longValueExact();
            String category = "Uncategorized";
            int best = 0;
            for (Map.Entry<String, Integer> e : categories.entrySet())
                if (e.getValue() > best || (e.getValue() == best && e.getKey().compareTo(category) < 0)) { best = e.getValue(); category = e.getKey(); }
            int count = g.size();
            String frequency = count >= 12 ? "DAILY" : count >= 3 ? "WEEKLY" : "MONTHLY";
            result.add(new Suggestion(label(g.get(g.size() - 1)), category, frequency, count, min, average, maxAmount, total));
        }
        result.sort(Comparator.comparingLong((Suggestion s) -> -s.total).thenComparing(s -> s.name.toLowerCase(Locale.ROOT)));
        return result.size() > max ? new ArrayList<>(result.subList(0, max)) : result;
    }

    private static String label(LedgerTransaction t) {
        String d = t.description.trim().replaceAll("\\s+", " ");
        if (!d.isEmpty()) return d;
        String c = t.categoryNameSnapshot.trim();
        return c.isEmpty() ? "Uncategorized" : c;
    }
}
