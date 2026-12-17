package com.example.financebuddy.ui.main;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.ui.FinanceViewModel;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

/** 4.6: warnings and limits for a repeating budget use the period the expense falls in. */
public class PeriodWarningsTest {
    @Test public void onlyTheExpensesPeriodCountsAndItsOwnLimitApplies() {
        Budget b = new Budget(); b.id = 1; b.name = "Home"; b.currency = "UGX"; b.period = "MONTHLY"; b.repeats = true;
        b.startDate = "2026-10-01"; b.endDate = "2026-10-31"; b.incomeMinor = 1_000_000; b.status = "ACTIVE";
        BudgetCategory food = new BudgetCategory(); food.id = 5; food.budgetId = 1; food.name = "Food"; food.allocationType = "FIXED"; food.limitMinor = 100_000;
        FinanceViewModel.State data = new FinanceViewModel.State();
        data.budgets = Collections.singletonList(b); data.categories = Collections.singletonList(food);
        LedgerTransaction october = new LedgerTransaction(); october.id = 9; october.budgetId = 1L; october.categoryId = 5L; october.currency = "UGX";
        october.date = "2026-10-10"; october.amountMinor = 90_000;
        data.transactions = Collections.singletonList(october);
        // November: October's 90,000 doesn't count, so 20,000 is fine
        assertTrue(ExpenseChecks.warnings(data, "UGX", "2026-11-05", 20_000, b, food, null).stream().noneMatch(w -> w.kind == ExpenseChecks.Warning.CATEGORY));
        // October: 90,000 + 20,000 is over its 100,000
        assertTrue(ExpenseChecks.warnings(data, "UGX", "2026-10-20", 20_000, b, food, null).stream().anyMatch(w -> w.kind == ExpenseChecks.Warning.CATEGORY && w.over == 10_000));
        // November with its own limit of 10,000
        BudgetPeriod nov = new BudgetPeriod(); nov.id = 3; nov.budgetId = 1; nov.periodStart = "2026-11-01"; nov.periodEnd = "2026-11-30"; nov.incomeMinor = 1_000_000;
        BudgetPeriodCategory own = new BudgetPeriodCategory(); own.periodId = 3; own.categoryId = 5; own.limitMinor = 10_000;
        data.periods = Collections.singletonList(nov); data.periodCategories = Collections.singletonList(own);
        assertTrue(ExpenseChecks.warnings(data, "UGX", "2026-11-05", 20_000, b, food, null).stream().anyMatch(w -> w.kind == ExpenseChecks.Warning.CATEGORY && w.over == 10_000));
        assertEquals(1, ExpenseChecks.budgetsFor(data, "UGX", "2027-05-01").size());   // still covered months later
    }
}
