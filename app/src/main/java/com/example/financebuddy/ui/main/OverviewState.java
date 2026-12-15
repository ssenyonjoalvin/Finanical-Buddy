package com.example.financebuddy.ui.main;

import com.example.financebuddy.data.entity.Budget;
import com.example.financebuddy.data.entity.LedgerTransaction;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

/** Everything the Overview tab shows, computed once (off the main thread) for one currency and period. Read-only. */
public final class OverviewState {
    /** Spending in one category over the period. */
    public static final class CategoryTotal {
        public final String name; public final long total;
        CategoryTotal(String name, long total) { this.name = name; this.total = total; }
    }
    /** An active budget's category at 80 % of its limit or more. */
    public static final class CategoryAlert {
        public final String name, budgetEnd; public final long spent, limit;
        CategoryAlert(String name, long spent, long limit, String budgetEnd) { this.name = name; this.spent = spent; this.limit = limit; this.budgetEnd = budgetEnd; }
    }

    public final String currency;
    public final LocalDate start, end;
    /** Over the period. */
    public final long income, expenses, savingsFlow, debtFlow, available, uncategorized;
    /** All-time balances. */
    public final long saved, debt;
    /** The same number of days just before the period, for the spending-change insight. */
    public final LocalDate priorStart, priorEnd;
    public final long priorExpenses;
    public final List<CategoryTotal> categories;
    public final List<CategoryAlert> alerts;
    public final List<Budget> activeBudgets;
    /** Up to four newest expenses in the period. */
    public final List<LedgerTransaction> recent;

    OverviewState(String currency, LocalDate start, LocalDate end, long income, long expenses, long savingsFlow, long debtFlow, long available,
                  long uncategorized, long saved, long debt, LocalDate priorStart, LocalDate priorEnd, long priorExpenses,
                  List<CategoryTotal> categories, List<CategoryAlert> alerts, List<Budget> activeBudgets, List<LedgerTransaction> recent) {
        this.currency = currency; this.start = start; this.end = end;
        this.income = income; this.expenses = expenses; this.savingsFlow = savingsFlow; this.debtFlow = debtFlow; this.available = available;
        this.uncategorized = uncategorized; this.saved = saved; this.debt = debt;
        this.priorStart = priorStart; this.priorEnd = priorEnd; this.priorExpenses = priorExpenses;
        this.categories = Collections.unmodifiableList(categories); this.alerts = Collections.unmodifiableList(alerts);
        this.activeBudgets = Collections.unmodifiableList(activeBudgets); this.recent = Collections.unmodifiableList(recent);
    }
}
