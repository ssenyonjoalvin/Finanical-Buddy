package com.example.financebuddy.ui.main;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.BudgetCalculations;
import com.example.financebuddy.ui.FinanceViewModel;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Builds an OverviewState from a data snapshot. Pure Java: safe on a background thread, unit-tested. */
public final class OverviewCalculator {
    private OverviewCalculator() {}

    public static OverviewState compute(FinanceViewModel.State data, String currency, LocalDate start, LocalDate end) {
        return compute(data, currency, start, end, LocalDate.now());
    }
    /** @throws ArithmeticException when totals exceed the supported range */
    public static OverviewState compute(FinanceViewModel.State data, String currency, LocalDate start, LocalDate end, LocalDate today) {
        String from = start.toString(), to = end.toString();
        long income = 0, expenses = 0, savingsFlow = 0, debtFlow = 0, saved = 0, debt = 0;
        for (Income i : data.income) if (in(i.currency, i.date, currency, from, to)) income = Math.addExact(income, i.amountMinor);
        for (LedgerTransaction t : data.transactions) if (in(t.currency, t.date, currency, from, to)) expenses = Math.addExact(expenses, t.amountMinor);
        for (SavingsContribution c : data.contributions) if (in(c.currency, c.date, currency, from, to)) savingsFlow = Math.addExact(savingsFlow, c.amountMinor);
        for (DebtPayment p : data.payments) if (in(p.currency, p.date, currency, from, to)) debtFlow = Math.addExact(debtFlow, p.amountMinor);
        for (SavingsGoal g : data.goals) if (g.currency.equals(currency)) saved = Math.addExact(saved, g.currentMinor);
        for (Debt d : data.debts) if (d.currency.equals(currency)) debt = Math.addExact(debt, d.outstandingMinor);
        long available = BudgetCalculations.actualAvailable(income, expenses, savingsFlow, debtFlow);

        List<Budget> active = new ArrayList<>();
        for (Budget b : data.budgets) if (b.currency.equals(currency) && b.status.equals("ACTIVE")) active.add(b);

        List<OverviewState.CategoryTotal> categories = new ArrayList<>();
        for (BudgetCategory c : data.categories) {
            long total = 0;
            for (LedgerTransaction t : data.transactions) if (t.categoryId != null && t.categoryId == c.id && in(t.currency, t.date, currency, from, to)) total = Math.addExact(total, t.amountMinor);
            if (total > 0) categories.add(new OverviewState.CategoryTotal(c.name, total));
        }
        long uncategorized = 0;
        for (LedgerTransaction t : data.transactions) if (t.categoryId == null && in(t.currency, t.date, currency, from, to)) uncategorized = Math.addExact(uncategorized, t.amountMinor);

        List<OverviewState.CategoryAlert> alerts = new ArrayList<>();
        for (Budget b : active) for (BudgetCategory c : data.categories) if (c.budgetId == b.id) {
            long spent = 0;
            for (LedgerTransaction t : data.transactions) if (Objects.equals(t.categoryId, c.id) && t.currency.equals(b.currency) && t.date.compareTo(b.startDate) >= 0 && t.date.compareTo(b.endDate) <= 0) spent = Math.addExact(spent, t.amountMinor);
            long limit = BudgetCalculations.categoryLimit(b.incomeMinor, c.allocationType, c.limitMinor, c.allocationPercentBasisPoints);
            if (limit > 0 && spent * 1.0 / limit >= 0.8) alerts.add(new OverviewState.CategoryAlert(c.name, spent, limit, b.endDate));
        }

        long days = ChronoUnit.DAYS.between(start, end) + 1;
        LocalDate priorStart = start.minusDays(days), priorEnd = start.minusDays(1);
        String ps = priorStart.toString(), pe = priorEnd.toString();
        long priorExpenses = 0;
        for (LedgerTransaction t : data.transactions) if (t.currency.equals(currency) && t.date.compareTo(ps) >= 0 && t.date.compareTo(pe) <= 0) priorExpenses = Math.addExact(priorExpenses, t.amountMinor);

        List<OverviewState.RecentEntry> recent = new ArrayList<>();
        Map<Long, String> categoryNames = new HashMap<>();
        for (BudgetCategory c : data.categories) categoryNames.put(c.id, c.name);
        List<Object> rows = new ArrayList<>();
        for (LedgerTransaction t : data.transactions) if (in(t.currency, t.date, currency, from, to)) rows.add(t);
        for (Income i : data.income) if (in(i.currency, i.date, currency, from, to)) rows.add(i);
        rows.sort((a, b) -> dateOf(b).compareTo(dateOf(a)));   // stable: same-day entries keep their database order
        for (Object row : rows.subList(0, Math.min(4, rows.size()))) {
            if (row instanceof LedgerTransaction) {
                LedgerTransaction t = (LedgerTransaction) row;
                String category = t.categoryId == null ? "Uncategorized" : categoryNames.getOrDefault(t.categoryId, "Uncategorized");
                recent.add(new OverviewState.RecentEntry(false, t.id, t.description.isEmpty() ? category : t.description, category, when(t.date, today), t.amountMinor));
            } else {
                Income i = (Income) row;
                recent.add(new OverviewState.RecentEntry(true, i.id, i.source.isEmpty() ? "Income" : i.source, "Income", when(i.date, today), i.amountMinor));
            }
        }

        List<SavingsGoal> topGoals = new ArrayList<>();
        for (SavingsGoal g : data.goals) if (g.currency.equals(currency) && "ACTIVE".equals(g.status)) topGoals.add(g);
        topGoals.sort(Comparator.comparingInt((SavingsGoal g) -> g.priority).thenComparing(g -> g.targetDate));
        topGoals = new ArrayList<>(topGoals.subList(0, Math.min(3, topGoals.size())));

        boolean hasWallets = false;
        for (Account a : data.accounts) if (a.liquid && "ACTIVE".equals(a.status) && a.currency.equals(currency)) hasWallets = true;
        long walletCash = hasWallets ? com.example.financebuddy.data.CashFlowInputs.liquid(data.accounts,
                com.example.financebuddy.data.WalletMath.balances(data.accounts, data.income, data.transactions, data.payments, data.contributions, data.transfers), currency) : 0;

        OverviewState.SafeToSpend safe = null;
        boolean thisMonthToDate = start.equals(today.withDayOfMonth(1)) && end.equals(today);
        if (thisMonthToDate && income > 0) {
            int daysLeft = today.lengthOfMonth() - today.getDayOfMonth() + 1;
            safe = new OverviewState.SafeToSpend(available, billsStillDue(data, currency, today), reservesLeft(data, currency, today), daysLeft);
        }

        return new OverviewState(currency, start, end, income, expenses, savingsFlow, debtFlow, available, uncategorized, saved, debt,
                priorStart, priorEnd, priorExpenses, categories, alerts, active, recent, topGoals, hasWallets, walletCash, safe);
    }

    /**
     * Active recurring expenses still to come this month, after today (today's are already recorded by the
     * recurring processor). Same rule as the month-end forecast (D11).
     */
    static long billsStillDue(FinanceViewModel.State data, String currency, LocalDate today) {
        LocalDate monthEnd = today.withDayOfMonth(today.lengthOfMonth());
        long due = 0;
        for (RecurringTransaction r : data.recurring) {
            if (!r.enabled || !"ACTIVE".equals(r.status) || !"EXPENSE".equals(r.type) || !r.currency.equals(currency)) continue;
            try {
                LocalDate next = LocalDate.parse(r.nextDate), anchor = com.example.financebuddy.domain.RecurrenceEngine.anchorOrDefault(r.anchorDate, next);
                LocalDate from = next.isAfter(today) ? next : today.plusDays(1);
                due = Math.addExact(due, Math.multiplyExact(r.amountMinor, com.example.financebuddy.domain.RecurrenceEngine.countBetween(anchor, r.frequency, from, monthEnd)));
            } catch (ArithmeticException tooLarge) { throw tooLarge;
            } catch (RuntimeException ignored) { }   // a schedule with a missing or bad date is skipped, as in the forecast
        }
        return due;
    }

    /**
     * What active budgets covering today still set aside for savings and debt: each budget's allocation less
     * what was already transferred. A transfer counts for a budget when it is linked to it, or unlinked and
     * dated inside it. Never below zero per budget.
     */
    static long reservesLeft(FinanceViewModel.State data, String currency, LocalDate today) {
        String day = today.toString();
        long left = 0;
        for (Budget b : data.budgets) {
            if (!"ACTIVE".equals(b.status) || !b.currency.equals(currency) || day.compareTo(b.startDate) < 0 || day.compareTo(b.endDate) > 0) continue;
            long saved = 0, repaid = 0;
            for (SavingsContribution c : data.contributions) if (c.currency.equals(currency) && countsFor(c.budgetId, c.date, b)) saved = Math.addExact(saved, c.amountMinor);
            for (DebtPayment p : data.payments) if (p.currency.equals(currency) && countsFor(p.budgetId, p.date, b)) repaid = Math.addExact(repaid, p.amountMinor);
            left = Math.addExact(left, Math.max(0, b.savingsAllocationMinor - saved));
            left = Math.addExact(left, Math.max(0, b.debtAllocationMinor - repaid));
        }
        return left;
    }
    private static String dateOf(Object row) { return row instanceof Income ? ((Income) row).date : ((LedgerTransaction) row).date; }
    /** "Today", "Yesterday", else e.g. "Dec 5" in the phone's language. */
    static String when(String date, LocalDate today) {
        try {
            LocalDate d = LocalDate.parse(date);
            if (d.equals(today)) return "Today";
            if (d.equals(today.minusDays(1))) return "Yesterday";
            return d.format(java.time.format.DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()));
        } catch (RuntimeException e) { return date; }
    }
    private static boolean countsFor(Long budgetId, String date, Budget b) {
        if (budgetId != null) return budgetId == b.id;
        return date.compareTo(b.startDate) >= 0 && date.compareTo(b.endDate) <= 0;
    }

    private static boolean in(String c, String date, String currency, String from, String to) {
        return currency.equals(c) && date.compareTo(from) >= 0 && date.compareTo(to) <= 0;
    }
}
