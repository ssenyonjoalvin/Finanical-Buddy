package com.example.financebuddy.data;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.ForecastVsActual;
import java.time.LocalDate;
import java.util.*;

/**
 * Stage 3.6 (R1.13, fixes D21): payments made against a plan count towards the budget created from that plan,
 * so the budget's "% used" is right. Also collects a plan's actual payments for planned vs actual.
 */
public final class BudgetLinks {
    private BudgetLinks() {}

    /** {budgetId, categoryId or 0}: the newest active budget made from {@code planId} that covers the payment; null when none. */
    public static long[] pick(List<Budget> budgets, List<BudgetCategory> categories, long planId, String currency, String date, String category) {
        Budget chosen = null;
        for (Budget b : budgets) {
            if (b.sourceScenarioId == null || b.sourceScenarioId != planId || !"ACTIVE".equals(b.status) || !b.currency.equals(currency)) continue;
            if (!BudgetPeriodPlans.covers(b, date)) continue;
            if (chosen == null || b.id > chosen.id) chosen = b;
        }
        if (chosen == null) return null;
        long categoryId = 0;
        for (BudgetCategory c : categories)
            if (c.budgetId == chosen.id && Categories.key(c.name).equals(Categories.key(category))) { categoryId = c.id; break; }
        return new long[]{chosen.id, categoryId};
    }

    /** Tags an expense that is not in any budget yet. Returns whether it changed. */
    static boolean tag(FinanceDatabase db, LedgerTransaction t, long planId, String category) {
        if (t.globalCategoryId == null && t.categoryId == null) {   // what the plan calls it, with or without a budget
            Category named = Categories.named(db, category);
            if (named != null) t.globalCategoryId = named.id;
        }
        if (t.budgetId != null) return false;   // the user's own choice is never overridden
        long[] link = pick(db.dao().getBudgets(), db.dao().getCategories(), planId, t.currency, t.date, category);
        if (link == null) return false;
        t.budgetId = link[0]; t.categoryId = link[1] == 0 ? null : link[1];
        return true;
    }

    /**
     * A checklist payment that is not in the plan's own budget counts like any other expense: against the budget limit for its
     * category ({@link Categories#match}). With a budget already set, only its limit line is filled in. When several budgets fit
     * and nobody was asked, it stays out of all of them rather than guessing. A closed period takes no new expenses.
     */
    static void count(FinanceDatabase db, LedgerTransaction t) {
        List<BudgetCategory> lines = db.dao().getCategories();
        if (t.budgetId != null) {
            BudgetCategory line = t.categoryId != null ? null : Categories.line(lines, t.budgetId, t.globalCategoryId, null);
            if (line != null) t.categoryId = line.id;
            return;
        }
        Categories.Match match = Categories.match(db.dao().getBudgets(), lines, t.globalCategoryId, t.currency, t.date);
        if (match.budget == null || closed(db, match.budget, t.date)) return;
        t.budgetId = match.budget.id; t.categoryId = match.line == null ? null : match.line.id;
    }
    private static boolean closed(FinanceDatabase db, Budget b, String date) {
        if (!b.repeats) return false;
        com.example.financebuddy.domain.BudgetPeriods.Period p = BudgetPeriodPlans.periodAt(b, LocalDate.parse(date));
        BudgetPeriod row = p == null ? null : BudgetPeriodPlans.override(db.dao().getPeriods(), b.id, p);
        return row != null && BudgetPeriod.CLOSED.equals(row.status);
    }

    /** After a budget is made from a plan: earlier payments of that plan in its dates join it (audited updates). Returns how many. */
    static int tagEarlierPayments(FinanceDatabase db, long planId) {
        int count = 0;
        for (Map.Entry<Long, String> e : paymentsOf(planId, db.scenarioDao().items(), db.scenarioDao().actuals(), db.dailyScenarioDao().sessions(),
                db.dailyScenarioDao().items(), db.dailyScenarioDao().records()).entrySet()) {
            LedgerTransaction t = db.dao().getTransaction(e.getKey());
            if (t == null || !"POSTED".equals(t.status) || !tag(db, t, planId, e.getValue())) continue;
            LedgerWriter.updateExpense(db, t, "Linked to the budget made from its plan");
            count++;
        }
        return count;
    }
    // i don't get it

    /** Transaction id → plan category, for every payment recorded against {@code planId} (plan actuals and daily checklist). */
    public static Map<Long, String> paymentsOf(long planId, List<ScenarioItem> items, List<ScenarioActual> actuals, List<DailyScenarioSession> sessions,
                                               List<DailyScenarioItem> dailyItems, List<ActualExpenseRecord> records) {
        Set<Long> planItems = new HashSet<>();
        for (ScenarioItem i : items) if (i.scenarioId == planId) planItems.add(i.id);
        Map<Long, String> result = new LinkedHashMap<>();
        for (ScenarioActual a : actuals) if (planItems.contains(a.itemId)) result.put(a.transactionId, a.category);
        Set<Long> planSessions = new HashSet<>();
        for (DailyScenarioSession s : sessions) if (s.scenarioId != null && s.scenarioId == planId) planSessions.add(s.id);
        Map<Long, DailyScenarioItem> daily = new HashMap<>();
        for (DailyScenarioItem i : dailyItems) if (planSessions.contains(i.sessionId)) daily.put(i.id, i);
        for (ActualExpenseRecord r : records) {
            DailyScenarioItem i = daily.get(r.dailyItemId);
            if (i != null && r.transactionId != null) result.putIfAbsent(r.transactionId, i.category);
        }
        return result;
    }

    /** The plan's posted payments as dated, categorised actuals (each payment once, voided ones left out). */
    public static List<ForecastVsActual.Actual> actuals(Map<Long, String> payments, List<LedgerTransaction> transactions, String currency) {
        List<ForecastVsActual.Actual> result = new ArrayList<>();
        for (LedgerTransaction t : transactions) {
            String category = payments.get(t.id);
            if (category != null && "POSTED".equals(t.status) && t.currency.equals(currency))
                result.add(new ForecastVsActual.Actual(LocalDate.parse(t.date), category, t.amountMinor));
        }
        return result;
    }
}
