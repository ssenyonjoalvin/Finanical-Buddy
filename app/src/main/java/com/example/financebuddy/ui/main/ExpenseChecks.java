package com.example.financebuddy.ui.main;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.BudgetCalculations;
import com.example.financebuddy.ui.FinanceViewModel;
import java.time.LocalDate;
import java.util.*;

/**
 * Plain-Java rules for recording an expense, shared by the full expense form and the quick-add sheet.
 * Hard rules (positive amount, budget and category match) stay in the repository; this class holds the
 * soft warnings and the quick-add defaults. No Android types, so every rule is unit-tested.
 */
public final class ExpenseChecks {
    private ExpenseChecks() {}

    /** A category chip: the category and the budget that owns it. */
    public static final class Choice {
        public final Budget budget; public final BudgetCategory category; public final String label;
        Choice(Budget budget, BudgetCategory category, String label) { this.budget = budget; this.category = category; this.label = label; }
    }

    public static boolean within(String date, Budget b) { return date.compareTo(b.startDate) >= 0 && date.compareTo(b.endDate) <= 0; }

    /** Budgets an expense of this currency on this date can go into: not archived, same currency, date inside the period. */
    public static List<Budget> budgetsFor(FinanceViewModel.State data, String currency, String date) {
        List<Budget> result = new ArrayList<>();
        for (Budget b : data.budgets) if (!"ARCHIVED".equals(b.status) && b.currency.equals(currency) && covers(date, b)) result.add(b);
        return result;
    }

    /** Does the budget take records dated {@code date}? A repeating budget takes any day from its first start (4.6). */
    public static boolean covers(String date, Budget b) { return com.example.financebuddy.data.BudgetPeriodPlans.covers(b, date); }

    /** The budget as it applies on {@code day}: for a repeating budget, that period's dates and plan (4.6). */
    public static Budget forDay(FinanceViewModel.State data, Budget b, String day) {
        if (!b.repeats) return b;
        com.example.financebuddy.domain.BudgetPeriods.Period p = com.example.financebuddy.data.BudgetPeriodPlans.periodAt(b, java.time.LocalDate.parse(day));
        if (p == null) return b;
        return com.example.financebuddy.data.BudgetPeriodPlans.effective(b, p, com.example.financebuddy.data.BudgetPeriodPlans.override(data.periods, b.id, p));
    }

    /** The saved row of the period an effective budget stands for, if any. */
    public static BudgetPeriod periodRow(FinanceViewModel.State data, Budget effective) {
        if (!effective.repeats) return null;
        for (BudgetPeriod row : data.periods) if (row.budgetId == effective.id && row.periodStart.equals(effective.startDate)) return row;
        return null;
    }

    /** A category's limit in the period an effective budget stands for: a per-period limit, else the budget's rule. */
    public static long periodLimit(FinanceViewModel.State data, BudgetCategory c, Budget effective) {
        BudgetPeriod row = periodRow(data, effective);
        if (row != null) for (BudgetPeriodCategory pc : data.periodCategories) if (pc.periodId == row.id && pc.categoryId == c.id) return pc.limitMinor;
        return categoryLimit(c, effective);
    }

    /** The budget an uncategorized quick expense goes into: the only one that fits, else none (we never guess between two). */
    public static Budget onlyBudget(FinanceViewModel.State data, String currency, String date) {
        List<Budget> fits = budgetsFor(data, currency, date);
        return fits.size() == 1 ? fits.get(0) : null;
    }

    /**
     * Category chips for the date: categories of the budgets that fit, most recently used first, then by name.
     * A name that appears in two budgets gets the budget's name added so the chips can be told apart.
     */
    public static List<Choice> categories(FinanceViewModel.State data, String currency, String date, int max) {
        Map<Long, Budget> budgets = new HashMap<>();
        for (Budget b : budgetsFor(data, currency, date)) budgets.put(b.id, b);
        Map<Long, String> lastUsed = new HashMap<>();
        for (LedgerTransaction t : data.transactions)
            if (t.categoryId != null && t.currency.equals(currency)) lastUsed.merge(t.categoryId, t.date, (a, b) -> a.compareTo(b) >= 0 ? a : b);
        List<BudgetCategory> fits = new ArrayList<>();
        Map<String, Integer> names = new HashMap<>();
        for (BudgetCategory c : data.categories) if (budgets.containsKey(c.budgetId) && !"ARCHIVED".equals(c.status)) { fits.add(c); names.merge(c.name, 1, Integer::sum); }
        fits.sort(Comparator.comparing((BudgetCategory c) -> lastUsed.getOrDefault(c.id, ""), Comparator.reverseOrder())
                .thenComparing(c -> c.name.toLowerCase(Locale.ROOT)));
        List<Choice> result = new ArrayList<>();
        for (BudgetCategory c : fits.subList(0, Math.min(max, fits.size()))) {
            Budget b = budgets.get(c.budgetId);
            result.add(new Choice(b, c, names.get(c.name) > 1 ? c.name + " · " + b.name : c.name));
        }
        return result;
    }

    /** Active wallets of the currency. */
    public static List<Account> wallets(FinanceViewModel.State data, String currency) {
        List<Account> result = new ArrayList<>();
        for (Account a : data.accounts) if ("ACTIVE".equals(a.status) && a.currency.equals(currency)) result.add(a);
        return result;
    }

    /** The wallet of the newest expense in this currency if it is still active, else the first cash wallet, else the first wallet, else null. */
    public static Account defaultWallet(FinanceViewModel.State data, String currency) {
        List<Account> active = wallets(data, currency);
        if (active.isEmpty()) return null;
        LedgerTransaction newest = null;
        for (LedgerTransaction t : data.transactions)
            if (t.currency.equals(currency) && t.accountId != null
                    && (newest == null || t.date.compareTo(newest.date) > 0 || (t.date.equals(newest.date) && t.id > newest.id))) newest = t;
        if (newest != null) for (Account a : active) if (a.id == newest.accountId) return a;
        for (Account a : active) if (Account.CASH.equals(a.type)) return a;
        return active.get(0);
    }

    // ---- the sums behind the warnings (moved here from AppScreen so both forms use the same rules)

    public static long budgetExpenses(FinanceViewModel.State data, Budget b) {
        long sum = 0;
        for (LedgerTransaction t : data.transactions)
            if (Objects.equals(t.budgetId, b.id) && t.currency.equals(b.currency) && within(t.date, b)) sum = Math.addExact(sum, t.amountMinor);
        return sum;
    }

    public static long categorySpent(FinanceViewModel.State data, BudgetCategory c, Budget b) {
        long sum = 0;
        for (LedgerTransaction t : data.transactions)
            if (Objects.equals(t.categoryId, c.id) && t.currency.equals(b.currency) && within(t.date, b)) sum = Math.addExact(sum, t.amountMinor);
        return sum;
    }

    public static long categoryLimit(BudgetCategory c, Budget b) {
        return BudgetCalculations.categoryLimit(b.incomeMinor, c.allocationType, c.limitMinor, c.allocationPercentBasisPoints);
    }

    /** Cash recorded up to and including {@code day}: income less expenses, savings and debt payments (one expense may be left out, e.g. the one being edited). */
    public static long cashBefore(FinanceViewModel.State data, String currency, String day, Long excludedExpense) {
        long income = 0, expenses = 0, savings = 0, debtPayments = 0;
        for (Income i : data.income) if (i.currency.equals(currency) && i.date.compareTo(day) <= 0) income = Math.addExact(income, i.amountMinor);
        for (LedgerTransaction t : data.transactions)
            if (t.currency.equals(currency) && t.date.compareTo(day) <= 0 && (excludedExpense == null || t.id != excludedExpense)) expenses = Math.addExact(expenses, t.amountMinor);
        for (SavingsContribution c : data.contributions) if (c.currency.equals(currency) && c.date.compareTo(day) <= 0) savings = Math.addExact(savings, c.amountMinor);
        for (DebtPayment p : data.payments) if (p.currency.equals(currency) && p.date.compareTo(day) <= 0) debtPayments = Math.addExact(debtPayments, p.amountMinor);
        return BudgetCalculations.actualAvailable(income, expenses, savings, debtPayments);
    }

    /** What a warning is about, with the amount it goes over by (minor units). */
    public static final class Warning {
        public static final int BUDGET = 0, CATEGORY = 1, CASH = 2;
        public final int kind; public final String name; public final long over;
        Warning(int kind, String name, long over) { this.kind = kind; this.name = name; this.over = over; }
    }

    /**
     * The soft warnings for saving {@code amount} on {@code day}: over the budget's plan, over the category's limit,
     * more than the cash recorded so far. {@code old} is the expense being edited (its amount is taken out first), or null.
     * Same rules the full form has always used; quick-add shows them inline instead of asking to confirm.
     */
    public static List<Warning> warnings(FinanceViewModel.State data, String currency, String day, long amount,
                                         Budget budget, BudgetCategory category, LedgerTransaction old) {
        List<Warning> result = new ArrayList<>();
        long previous = old == null ? 0 : old.amountMinor;
        if (budget != null) {
            budget = forDay(data, budget, day);   // a repeating budget: the period the expense falls in
            long planned = Math.addExact(Math.addExact(budgetExpenses(data, budget) - (old != null && Objects.equals(old.budgetId, budget.id) ? previous : 0), amount),
                    Math.addExact(budget.savingsAllocationMinor, budget.debtAllocationMinor));
            if (planned > budget.incomeMinor) result.add(new Warning(Warning.BUDGET, budget.name, planned - budget.incomeMinor));
            if (category != null) {
                long spent = Math.addExact(categorySpent(data, category, budget) - (old != null && Objects.equals(old.categoryId, category.id) ? previous : 0), amount);
                long limit = periodLimit(data, category, budget);
                if (spent > limit) result.add(new Warning(Warning.CATEGORY, category.name, spent - limit));
            }
        }
        long cash = cashBefore(data, currency, day, old == null ? null : old.id);
        if (amount > cash) result.add(new Warning(Warning.CASH, currency, amount - Math.max(0, cash)));
        return result;
    }

    /** The date a quick expense may use: not in the future. */
    public static boolean allowedDate(LocalDate date, LocalDate today) { return !date.isAfter(today); }
}
