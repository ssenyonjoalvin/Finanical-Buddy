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

    /** "Safe to spend today" and the parts it is made of (all in minor units of the currency). */
    public static final class SafeToSpend {
        /** Recorded income less recorded outflows, month to date. */
        public final long available;
        /** Recurring expenses still to come this month (after today). */
        public final long billsStillDue;
        /** Savings and debt amounts the active budget still sets aside this month. */
        public final long reservesLeft;
        /** Days left in the month, today included. */
        public final int daysLeft;
        /** (available − bills − reserves) ÷ days, rounded down; negative when the plan is already over. */
        public final long perDay;
        SafeToSpend(long available, long billsStillDue, long reservesLeft, int daysLeft) {
            this.available = available; this.billsStillDue = billsStillDue; this.reservesLeft = reservesLeft; this.daysLeft = daysLeft;
            perDay = Math.floorDiv(Math.subtractExact(Math.subtractExact(available, billsStillDue), reservesLeft), daysLeft);
        }
    }

    /** One line of "Recent transactions": an expense or an income entry. */
    public static final class RecentEntry {
        public final boolean income; public final long id; public final String title, category, when; public final long amount;
        RecentEntry(boolean income, long id, String title, String category, String when, long amount) {
            this.income = income; this.id = id; this.title = title; this.category = category; this.when = when; this.amount = amount;
        }
    }

    /** Spending per week, month or year, oldest first; the last bucket is the current one. */
    public static final class Chart {
        public final List<String> labels; public final List<Long> totals;
        /** Percent change of the current bucket against the one before; null when the one before is 0. */
        public final Integer changePercent;
        Chart(List<String> labels, List<Long> totals, Integer changePercent) {
            this.labels = Collections.unmodifiableList(labels); this.totals = Collections.unmodifiableList(totals); this.changePercent = changePercent;
        }
        public long current() { return totals.isEmpty() ? 0 : totals.get(totals.size() - 1); }
    }
    /** A category's share of the period's spending (same-named categories of different budgets added together). */
    public static final class TopCategory {
        public final String name; public final long total; public final int percent;
        TopCategory(String name, long total, int percent) { this.name = name; this.total = total; this.percent = percent; }
    }

    public final String currency;
    /** Week, Month and Year charts (index 0, 1, 2). */
    public final List<Chart> charts;
    /** Up to five biggest categories of the period, then othersTotal for the rest. */
    public final List<TopCategory> topCategories;
    public final long othersTotal;
    public final int othersPercent;
    /** True when the currency has at least one active, liquid wallet; walletCash is then their balance today. */
    public final boolean hasWallets;
    public final long walletCash;
    /** v9: of walletCash, how much is reserved for goals and other purposes (not free to use). */
    public long reservedCash;
    /** v9: what can be spent from those wallets, and how much of the reservations no wallet has money for. */
    public long freeCash, reservedShort;
    /** What the period did to the wallets: income less spending and debt payments. Saving for a goal stays in the wallet, so it isn't an outflow. */
    public final long netChange;
    /** Null unless the period is this month to date and income has been recorded. */
    public final SafeToSpend safeToSpend;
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
    /** Up to four newest expenses and income entries in the period, newest first. */
    public final List<RecentEntry> recent;
    /** Up to three active goals of the currency, highest priority (1) first, then the nearest target date. */
    public final List<com.example.financebuddy.data.entity.SavingsGoal> topGoals;

    OverviewState(String currency, LocalDate start, LocalDate end, long income, long expenses, long savingsFlow, long debtFlow, long available,
                  long uncategorized, long saved, long debt, LocalDate priorStart, LocalDate priorEnd, long priorExpenses,
                  List<CategoryTotal> categories, List<CategoryAlert> alerts, List<Budget> activeBudgets, List<RecentEntry> recent,
                  List<com.example.financebuddy.data.entity.SavingsGoal> topGoals, boolean hasWallets, long walletCash, SafeToSpend safeToSpend,
                  List<Chart> charts, List<TopCategory> topCategories, long othersTotal, int othersPercent) {
        this.charts = Collections.unmodifiableList(charts); this.topCategories = Collections.unmodifiableList(topCategories);
        this.othersTotal = othersTotal; this.othersPercent = othersPercent;
        this.topGoals = Collections.unmodifiableList(topGoals);
        this.currency = currency; this.hasWallets = hasWallets; this.walletCash = walletCash; this.safeToSpend = safeToSpend; this.start = start; this.end = end;
        this.income = income; this.expenses = expenses; this.savingsFlow = savingsFlow; this.debtFlow = debtFlow; this.available = available;
        this.netChange = Math.subtractExact(Math.subtractExact(income, expenses), debtFlow);
        this.uncategorized = uncategorized; this.saved = saved; this.debt = debt;
        this.priorStart = priorStart; this.priorEnd = priorEnd; this.priorExpenses = priorExpenses;
        this.categories = Collections.unmodifiableList(categories); this.alerts = Collections.unmodifiableList(alerts);
        this.activeBudgets = Collections.unmodifiableList(activeBudgets); this.recent = Collections.unmodifiableList(recent);
    }
}
