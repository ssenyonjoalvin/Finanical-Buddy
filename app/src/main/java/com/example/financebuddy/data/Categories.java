package com.example.financebuddy.data;

import com.example.financebuddy.data.entity.*;
import java.util.*;

/** The app-wide category list: how names are compared, and which budget limit an expense counts against. */
public final class Categories {
    private Categories() {}

    /** What a new installation starts with. */
    public static final List<String> STARTERS = Collections.unmodifiableList(Arrays.asList(
            "Food & groceries", "Transport", "Rent & housing", "Utilities", "Airtime & data", "School fees",
            "Health", "Family support", "Church & giving", "Savings (SACCO)", "Personal care", "Entertainment"));

    public static String clean(String name) { return name == null ? "" : name.trim().replaceAll("\\s+", " "); }
    /** Names are the same category when their keys are equal (case and spacing ignored). */
    public static String key(String name) { return clean(name).toLowerCase(Locale.ROOT); }

    /** The category with this name, created if there is none. Call inside a transaction. Null for an empty name. */
    static Category named(FinanceDatabase db, String name) {
        String key = key(name);
        if (key.isEmpty()) return null;
        Category c = db.dao().getGlobalCategoryByKey(key);
        if (c != null) return c;
        c = new Category(); c.name = clean(name); c.nameKey = key;
        c.id = db.dao().insertGlobalCategory(c);
        return c;
    }

    /** The category a budget line stands for (lines written before v10 are linked on first use). */
    static Long ofLine(FinanceDatabase db, BudgetCategory line) {
        if (line.globalCategoryId == null) {
            Category c = named(db, line.name);
            if (c == null) return null;
            line.globalCategoryId = c.id; db.dao().updateCategory(line);
        }
        return line.globalCategoryId;
    }

    /** The outcome of {@link #match}. */
    public static final class Match {
        /** The budget the expense goes into; null for none. */
        public final Budget budget;
        /** The limit it counts against; null when the budget has no limit for the category. */
        public final BudgetCategory line;
        /** More than one budget has a limit for the category: the user must choose. Empty otherwise. */
        public final List<Budget> choices;
        Match(Budget budget, BudgetCategory line, List<Budget> choices) { this.budget = budget; this.line = line; this.choices = choices; }
        public boolean mustAsk() { return !choices.isEmpty(); }
    }

    /**
     * Which budget limit an expense counts against. Only active budgets in the same currency that cover the date are looked at:
     * one of them has a limit for the category → that limit; several have → ask, never guess; none has → the budget itself when
     * it is the only one, else no budget.
     */
    public static Match match(List<Budget> budgets, List<BudgetCategory> lines, Long categoryId, String currency, String date) {
        List<Budget> open = new ArrayList<>(), limited = new ArrayList<>();
        for (Budget b : budgets) {
            if (!"ACTIVE".equals(b.status) || !b.currency.equals(currency) || !BudgetPeriodPlans.covers(b, date)) continue;
            open.add(b);
            if (line(lines, b.id, categoryId, null) != null) limited.add(b);
        }
        if (limited.size() > 1) return new Match(null, null, limited);
        if (limited.size() == 1) return new Match(limited.get(0), line(lines, limited.get(0).id, categoryId, null), Collections.emptyList());
        return new Match(open.size() == 1 ? open.get(0) : null, null, Collections.emptyList());
    }

    /** The budget's limit line for a category, or null. {@code current} (the record's present line) wins when it still fits. */
    public static BudgetCategory line(List<BudgetCategory> lines, long budgetId, Long categoryId, Long current) {
        if (categoryId == null) return null;
        BudgetCategory found = null;
        for (BudgetCategory c : lines) {
            if (c.budgetId != budgetId || !categoryId.equals(c.globalCategoryId)) continue;
            if (current != null && c.id == current) return c;
            if (found == null && !"ARCHIVED".equals(c.status)) found = c;
        }
        return found;
    }
}
