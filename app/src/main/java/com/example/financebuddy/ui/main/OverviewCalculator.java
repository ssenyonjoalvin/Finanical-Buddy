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

    /** @throws ArithmeticException when totals exceed the supported range */
    public static OverviewState compute(FinanceViewModel.State data, String currency, LocalDate start, LocalDate end) {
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

        List<LedgerTransaction> recent = new ArrayList<>();
        for (LedgerTransaction t : data.transactions) if (in(t.currency, t.date, currency, from, to)) recent.add(t);
        recent.sort((a, b) -> b.date.compareTo(a.date));
        recent = new ArrayList<>(recent.subList(0, Math.min(4, recent.size())));

        return new OverviewState(currency, start, end, income, expenses, savingsFlow, debtFlow, available, uncategorized, saved, debt,
                priorStart, priorEnd, priorExpenses, categories, alerts, active, recent);
    }

    private static boolean in(String c, String date, String currency, String from, String to) {
        return currency.equals(c) && date.compareTo(from) >= 0 && date.compareTo(to) <= 0;
    }
}
