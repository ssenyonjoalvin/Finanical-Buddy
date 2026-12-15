package com.example.financebuddy.ui.main;

import static org.junit.Assert.*;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.ui.FinanceViewModel;
import java.time.LocalDate;
import java.util.*;
import org.junit.Test;

public class OverviewCalculatorTest {
    private static final LocalDate DEC_1 = LocalDate.of(2026, 12, 1), DEC_31 = LocalDate.of(2026, 12, 31);

    private static Income income(long minor, String currency, String date) { Income i = new Income(); i.amountMinor = minor; i.currency = currency; i.date = date; return i; }
    private static LedgerTransaction expense(long id, long minor, String date, Long category) {
        LedgerTransaction t = new LedgerTransaction(); t.id = id; t.amountMinor = minor; t.date = date; t.categoryId = category; return t;
    }
    private static FinanceViewModel.State data() {
        FinanceViewModel.State s = new FinanceViewModel.State();
        Budget b = new Budget(); b.id = 1; b.name = "December"; b.currency = "UGX"; b.status = "ACTIVE"; b.startDate = "2026-12-01"; b.endDate = "2026-12-31"; b.incomeMinor = 1_000_000;
        Budget old = new Budget(); old.id = 2; old.name = "Old"; old.currency = "UGX"; old.status = "ARCHIVED"; old.startDate = "2026-11-01"; old.endDate = "2026-11-30";
        s.budgets = List.of(b, old);
        BudgetCategory food = new BudgetCategory(); food.id = 7; food.budgetId = 1; food.name = "Food"; food.allocationType = "FIXED"; food.limitMinor = 100_000;
        BudgetCategory rent = new BudgetCategory(); rent.id = 8; rent.budgetId = 1; rent.name = "Rent"; rent.allocationType = "FIXED"; rent.limitMinor = 500_000;
        s.categories = List.of(food, rent);
        s.income = List.of(income(800_000, "UGX", "2026-12-25"), income(300_000, "UGX", "2026-11-25"), income(50, "USD", "2026-12-02"));
        s.transactions = List.of(expense(1, 85_000, "2026-12-03", 7L), expense(2, 10_000, "2026-12-09", null), expense(3, 20_000, "2026-12-05", 7L),
                expense(4, 5_000, "2026-12-07", null), expense(5, 40_000, "2026-11-20", 7L));
        SavingsContribution c = new SavingsContribution(); c.currency = "UGX"; c.date = "2026-12-05"; c.amountMinor = 100_000; s.contributions = List.of(c);
        DebtPayment p = new DebtPayment(); p.currency = "UGX"; p.date = "2026-12-10"; p.amountMinor = 200_000; s.payments = List.of(p);
        SavingsGoal g = new SavingsGoal(); g.currency = "UGX"; g.currentMinor = 150_000; s.goals = List.of(g);
        Debt d = new Debt(); d.currency = "UGX"; d.outstandingMinor = 800_000; d.deadline = "2027-03-31"; s.debts = List.of(d);
        return s;
    }

    @Test public void periodTotalsAndBalances() {
        OverviewState s = OverviewCalculator.compute(data(), "UGX", DEC_1, DEC_31);
        assertEquals(800_000, s.income);                 // November and USD left out
        assertEquals(120_000, s.expenses);
        assertEquals(100_000, s.savingsFlow);
        assertEquals(200_000, s.debtFlow);
        assertEquals(380_000, s.available);              // 800,000 − 120,000 − 100,000 − 200,000
        assertEquals(150_000, s.saved);
        assertEquals(800_000, s.debt);
    }

    @Test public void spendingByCategoryAndUncategorized() {
        OverviewState s = OverviewCalculator.compute(data(), "UGX", DEC_1, DEC_31);
        assertEquals(1, s.categories.size());            // Rent has no spending: not listed
        assertEquals("Food", s.categories.get(0).name);
        assertEquals(105_000, s.categories.get(0).total);
        assertEquals(15_000, s.uncategorized);
    }

    @Test public void alertsAtEightyPercentOfALimit() {
        OverviewState s = OverviewCalculator.compute(data(), "UGX", DEC_1, DEC_31);
        assertEquals(1, s.alerts.size());
        OverviewState.CategoryAlert a = s.alerts.get(0);
        assertEquals("Food", a.name); assertEquals(105_000, a.spent); assertEquals(100_000, a.limit); assertEquals("2026-12-31", a.budgetEnd);
        assertEquals("only active budgets of this currency", 1, s.activeBudgets.size());
    }

    @Test public void priorPeriodHasTheSameLength() {
        OverviewState s = OverviewCalculator.compute(data(), "UGX", DEC_1, DEC_31);
        assertEquals(LocalDate.of(2026, 10, 31), s.priorStart);
        assertEquals(LocalDate.of(2026, 11, 30), s.priorEnd);
        assertEquals(40_000, s.priorExpenses);
    }

    @Test public void recentShowsTheFourNewestOfThePeriod() {
        OverviewState s = OverviewCalculator.compute(data(), "UGX", DEC_1, DEC_31);
        List<Long> ids = new ArrayList<>();
        for (LedgerTransaction t : s.recent) ids.add(t.id);
        assertEquals(Arrays.asList(2L, 4L, 3L, 1L), ids);
    }

    @Test public void resultIsReadOnly() {
        OverviewState s = OverviewCalculator.compute(data(), "UGX", DEC_1, DEC_31);
        assertThrows(UnsupportedOperationException.class, () -> s.recent.clear());
        assertThrows(UnsupportedOperationException.class, () -> s.categories.add(null));
    }

    @Test public void overflowIsReported() {
        FinanceViewModel.State d = new FinanceViewModel.State();
        d.income = List.of(income(Long.MAX_VALUE, "UGX", "2026-12-01"), income(1, "UGX", "2026-12-02"));
        assertThrows(ArithmeticException.class, () -> OverviewCalculator.compute(d, "UGX", DEC_1, DEC_31));
    }

    @Test public void emptyDataGivesZeros() {
        OverviewState s = OverviewCalculator.compute(new FinanceViewModel.State(), "UGX", DEC_1, DEC_31);
        assertEquals(0, s.available); assertTrue(s.recent.isEmpty()); assertTrue(s.categories.isEmpty()); assertTrue(s.alerts.isEmpty());
    }
}
