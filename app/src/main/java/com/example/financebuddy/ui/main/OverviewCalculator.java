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
        Map<String, Long> byCategory = new LinkedHashMap<>();   // the same category in two budgets is one line
        long uncategorized = 0;
        for (LedgerTransaction t : data.transactions) {
            if (!in(t.currency, t.date, currency, from, to)) continue;
            if (t.categoryId == null && t.globalCategoryId == null) uncategorized = Math.addExact(uncategorized, t.amountMinor);
            else byCategory.merge(data.categoryName(t), t.amountMinor, Math::addExact);
        }
        for (Map.Entry<String, Long> e : byCategory.entrySet()) if (e.getValue() > 0) categories.add(new OverviewState.CategoryTotal(e.getKey(), e.getValue()));

        List<OverviewState.CategoryAlert> alerts = new ArrayList<>();
        for (Budget raw : active) for (BudgetCategory c : data.categories) if (c.budgetId == raw.id) {
            Budget b = ExpenseChecks.forDay(data, raw, today.toString());   // a repeating budget: this period
            if (raw.repeats && !ExpenseChecks.within(today.toString(), b)) continue;
            long spent = 0;
            for (LedgerTransaction t : data.transactions) if (Objects.equals(t.categoryId, c.id) && t.currency.equals(b.currency) && t.date.compareTo(b.startDate) >= 0 && t.date.compareTo(b.endDate) <= 0) spent = Math.addExact(spent, t.amountMinor);
            long limit = ExpenseChecks.periodLimit(data, c, b);
            if (limit > 0 && spent * 1.0 / limit >= 0.8) alerts.add(new OverviewState.CategoryAlert(c.name, spent, limit, b.endDate));
        }

        long days = ChronoUnit.DAYS.between(start, end) + 1;
        LocalDate priorStart = start.minusDays(days), priorEnd = start.minusDays(1);
        String ps = priorStart.toString(), pe = priorEnd.toString();
        long priorExpenses = 0;
        for (LedgerTransaction t : data.transactions) if (t.currency.equals(currency) && t.date.compareTo(ps) >= 0 && t.date.compareTo(pe) <= 0) priorExpenses = Math.addExact(priorExpenses, t.amountMinor);

        List<OverviewState.RecentEntry> recent = new ArrayList<>();
        List<Object> rows = new ArrayList<>();
        for (LedgerTransaction t : data.transactions) if (in(t.currency, t.date, currency, from, to)) rows.add(t);
        for (Income i : data.income) if (in(i.currency, i.date, currency, from, to)) rows.add(i);
        rows.sort((a, b) -> dateOf(b).compareTo(dateOf(a)));   // stable: same-day entries keep their database order
        for (Object row : rows.subList(0, Math.min(4, rows.size()))) {
            if (row instanceof LedgerTransaction) {
                LedgerTransaction t = (LedgerTransaction) row;
                String category = data.categoryName(t);
                recent.add(new OverviewState.RecentEntry(false, t.id, t.description.trim().isEmpty() ? category : t.description.trim(), category, when(t.date, today), t.amountMinor));
            } else {
                Income i = (Income) row;
                recent.add(new OverviewState.RecentEntry(true, i.id, i.source.trim().isEmpty() ? "Income" : i.source.trim(), "Income", when(i.date, today), i.amountMinor));
            }
        }

        List<SavingsGoal> topGoals = new ArrayList<>();
        for (SavingsGoal g : data.goals) if (g.currency.equals(currency) && "ACTIVE".equals(g.status)) topGoals.add(g);
        topGoals.sort(Comparator.comparingInt((SavingsGoal g) -> g.position).thenComparingInt(g -> g.priority).thenComparing(g -> g.targetDate));
        topGoals = new ArrayList<>(topGoals.subList(0, Math.min(3, topGoals.size())));

        boolean hasWallets = false;
        for (Account a : data.accounts) if (a.liquid && "ACTIVE".equals(a.status) && a.currency.equals(currency)) hasWallets = true;
        long walletCash = hasWallets ? com.example.financebuddy.data.CashFlowInputs.liquid(data.accounts,
                com.example.financebuddy.data.WalletMath.balances(data.accounts, data.income, data.transactions, data.payments, data.transfers), currency) : 0;

        OverviewState.SafeToSpend safe = null;
        boolean thisMonthToDate = start.equals(today.withDayOfMonth(1)) && end.equals(today);
        if (thisMonthToDate && income > 0) {
            int daysLeft = today.lengthOfMonth() - today.getDayOfMonth() + 1;
            safe = new OverviewState.SafeToSpend(available, billsStillDue(data, currency, today), reservesLeft(data, currency, today), daysLeft);
        }

        OverviewState result = new OverviewState(currency, start, end, income, expenses, savingsFlow, debtFlow, available, uncategorized, saved, debt,
                priorStart, priorEnd, priorExpenses, categories, alerts, active, recent, topGoals, hasWallets, walletCash, safe,
                Arrays.asList(chart(data, currency, today, WEEK), chart(data, currency, today, MONTH), chart(data, currency, today, YEAR)),
                topCategories(categories, uncategorized, expenses), others(categories, uncategorized, expenses), share(others(categories, uncategorized, expenses), expenses));
        if (hasWallets) {   // v9: money reserved inside liquid wallets is not free to use
            Map<Long, Long> reserved = com.example.financebuddy.data.WalletMath.reserved(data.reservations);
            Map<Long, Long> balances = com.example.financebuddy.data.WalletMath.balances(data.accounts, data.income, data.transactions, data.payments, data.transfers);
            result.freeCash = com.example.financebuddy.data.CashFlowInputs.free(data.accounts, balances, reserved, currency);
            for (Account a : data.accounts)
                if (a.liquid && "ACTIVE".equals(a.status) && a.currency.equals(currency)) {
                    long wanted = Math.max(0, reserved.getOrDefault(a.id, 0L)), held = com.example.financebuddy.data.WalletMath.held(balances.getOrDefault(a.id, a.openingBalanceMinor), wanted);
                    result.reservedCash = Math.addExact(result.reservedCash, held);
                    result.reservedShort = Math.addExact(result.reservedShort, wanted - held);
                }
        }
        return result;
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
        for (Budget raw : data.budgets) {
            if (!"ACTIVE".equals(raw.status) || !raw.currency.equals(currency)) continue;
            Budget b = ExpenseChecks.forDay(data, raw, day);   // a repeating budget: this period's plan and dates
            if (day.compareTo(b.startDate) < 0 || day.compareTo(b.endDate) > 0) continue;
            long saved = 0, repaid = 0;
            for (SavingsContribution c : data.contributions) if (c.currency.equals(currency) && countsFor(c.budgetId, c.date, b)) saved = Math.addExact(saved, c.amountMinor);
            for (DebtPayment p : data.payments) if (p.currency.equals(currency) && countsFor(p.budgetId, p.date, b)) repaid = Math.addExact(repaid, p.amountMinor);
            left = Math.addExact(left, Math.max(0, b.savingsAllocationMinor - saved));
            left = Math.addExact(left, Math.max(0, b.debtAllocationMinor - repaid));
        }
        return left;
    }
    public static final int WEEK = 0, MONTH = 1, YEAR = 2;
    /** Bars per chart: six weeks, six months, four years. */
    static final int[] BUCKETS = {6, 6, 4};

    /** Spending (expenses only) of the currency in each of the last few weeks (Monday start), months or years. */
    static OverviewState.Chart chart(FinanceViewModel.State data, String currency, LocalDate today, int size) {
        int n = BUCKETS[size];
        LocalDate[] starts = new LocalDate[n + 1];
        LocalDate current = size == WEEK ? today.minusDays(today.getDayOfWeek().getValue() - 1) : size == MONTH ? today.withDayOfMonth(1) : today.withDayOfYear(1);
        for (int i = 0; i <= n; i++) {
            int back = n - 1 - i;   // i = n is the start of the next bucket (exclusive end)
            starts[i] = size == WEEK ? current.minusWeeks(back) : size == MONTH ? current.minusMonths(back) : current.minusYears(back);
        }
        long[] totals = new long[n];
        for (LedgerTransaction t : data.transactions) {
            if (!t.currency.equals(currency)) continue;
            for (int i = 0; i < n; i++)
                if (t.date.compareTo(starts[i].toString()) >= 0 && t.date.compareTo(starts[i + 1].toString()) < 0) { totals[i] = Math.addExact(totals[i], t.amountMinor); break; }
        }
        List<String> labels = new ArrayList<>(); List<Long> values = new ArrayList<>();
        java.time.format.DateTimeFormatter week = java.time.format.DateTimeFormatter.ofPattern("MMM d", Locale.getDefault()),
                month = java.time.format.DateTimeFormatter.ofPattern("MMM", Locale.getDefault());
        for (int i = 0; i < n; i++) {
            labels.add(size == WEEK ? starts[i].format(week) : size == MONTH ? starts[i].format(month) : String.valueOf(starts[i].getYear()));
            values.add(totals[i]);
        }
        long now = totals[n - 1], before = n > 1 ? totals[n - 2] : 0;
        Integer change = before == 0 ? null : new java.math.BigDecimal(now - before).multiply(java.math.BigDecimal.valueOf(100))
                .divide(java.math.BigDecimal.valueOf(before), 0, java.math.RoundingMode.HALF_UP).intValueExact();
        return new OverviewState.Chart(labels, values, change);
    }

    /** Biggest five by total; categories with the same name are one entry; uncategorized spending competes too. */
    static List<OverviewState.TopCategory> topCategories(List<OverviewState.CategoryTotal> categories, long uncategorized, long expenses) {
        Map<String, Long> byName = new LinkedHashMap<>();
        for (OverviewState.CategoryTotal c : categories) byName.merge(c.name, c.total, Math::addExact);
        if (uncategorized > 0) byName.merge("Uncategorized", uncategorized, Math::addExact);
        List<Map.Entry<String, Long>> sorted = new ArrayList<>(byName.entrySet());
        sorted.sort((a, b) -> Long.compare(b.getValue(), a.getValue()));   // stable: ties keep category order
        List<OverviewState.TopCategory> top = new ArrayList<>();
        for (Map.Entry<String, Long> e : sorted.subList(0, Math.min(5, sorted.size()))) top.add(new OverviewState.TopCategory(e.getKey(), e.getValue(), share(e.getValue(), expenses)));
        return top;
    }
    static long others(List<OverviewState.CategoryTotal> categories, long uncategorized, long expenses) {
        long shown = 0;
        for (OverviewState.TopCategory c : topCategories(categories, uncategorized, expenses)) shown = Math.addExact(shown, c.total);
        return Math.max(0, expenses - shown);
    }
    /** Whole percent of total, half up; 0 when total is 0. */
    static int share(long part, long total) {
        if (total <= 0) return 0;
        return java.math.BigDecimal.valueOf(part).multiply(java.math.BigDecimal.valueOf(100)).divide(java.math.BigDecimal.valueOf(total), 0, java.math.RoundingMode.HALF_UP).intValue();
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
        if (budgetId != null && !b.repeats) return budgetId == b.id;
        if (budgetId != null && budgetId != b.id) return false;
        return date.compareTo(b.startDate) >= 0 && date.compareTo(b.endDate) <= 0;
    }

    private static boolean in(String c, String date, String currency, String from, String to) {
        return currency.equals(c) && date.compareTo(from) >= 0 && date.compareTo(to) <= 0;
    }
}
