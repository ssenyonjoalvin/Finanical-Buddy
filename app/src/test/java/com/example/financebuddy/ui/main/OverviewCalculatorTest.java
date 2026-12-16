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

    @Test public void recentMixesIncomeAndExpensesNewestFirst() {
        OverviewState s = OverviewCalculator.compute(data(), "UGX", DEC_1, DEC_31, DEC_31);
        List<String> rows = new ArrayList<>();
        for (OverviewState.RecentEntry e : s.recent) rows.add((e.income ? "income " : "expense ") + e.id + " " + e.category);
        // Salary 12-25, then expenses 12-09 (no category), 12-07 (none), 12-05 (Food); November and USD left out
        assertEquals(Arrays.asList("income 0 Income", "expense 2 Uncategorized", "expense 4 Uncategorized", "expense 3 Food"), rows);
        assertEquals("an expense without a description is titled by its category", "Uncategorized", s.recent.get(1).title);
    }

    @Test public void datesReadAsTodayYesterdayOrMonthDay() {
        LocalDate today = LocalDate.of(2026, 12, 16);
        assertEquals("Today", OverviewCalculator.when("2026-12-16", today));
        assertEquals("Yesterday", OverviewCalculator.when("2026-12-15", today));
        assertNotEquals("Today", OverviewCalculator.when("2026-12-05", today));
        assertEquals("an unreadable date is shown as stored", "soon", OverviewCalculator.when("soon", today));
    }

    @Test public void topGoalsByPriorityThenDate() {
        FinanceViewModel.State d = new FinanceViewModel.State();
        d.goals = List.of(goal(1, 2, "2027-01-01", "ACTIVE", "UGX"), goal(2, 1, "2027-09-01", "ACTIVE", "UGX"), goal(3, 1, "2027-03-01", "ACTIVE", "UGX"),
                goal(4, 1, "2027-02-01", "COMPLETED", "UGX"), goal(5, 1, "2027-02-01", "ACTIVE", "USD"), goal(6, 3, "2027-01-01", "ACTIVE", "UGX"));
        List<Long> ids = new ArrayList<>();
        for (SavingsGoal g : OverviewCalculator.compute(d, "UGX", DEC_1, DEC_31).topGoals) ids.add(g.id);
        assertEquals(Arrays.asList(3L, 2L, 1L), ids);   // priority 1 by date, then priority 2; completed, USD and the fourth left out
    }
    private static SavingsGoal goal(long id, int priority, String date, String status, String currency) {
        SavingsGoal g = new SavingsGoal(); g.id = id; g.priority = priority; g.targetDate = date; g.status = status; g.currency = currency; return g;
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

    // ---- 4.2: wallet cash and "safe to spend today" (today = 2026-12-15, period = this month to date)
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    private static FinanceViewModel.State month() {
        FinanceViewModel.State s = new FinanceViewModel.State();
        s.income = List.of(income(800_000, "UGX", "2026-12-10"));
        s.transactions = List.of(expense(1, 100_000, "2026-12-12", null));
        Budget b = new Budget(); b.id = 1; b.currency = "UGX"; b.status = "ACTIVE"; b.startDate = "2026-12-01"; b.endDate = "2026-12-31";
        b.savingsAllocationMinor = 100_000; b.debtAllocationMinor = 50_000; s.budgets = List.of(b);
        SavingsContribution c = new SavingsContribution(); c.currency = "UGX"; c.date = "2026-12-05"; c.amountMinor = 30_000; c.budgetId = 1L;
        s.contributions = List.of(c);
        DebtPayment p = new DebtPayment(); p.currency = "UGX"; p.date = "2026-12-05"; p.amountMinor = 60_000;   // unlinked, inside the budget
        s.payments = List.of(p);
        s.recurring = List.of(bill(150_000, "2026-12-20", true, "EXPENSE"), bill(99_000, "2026-12-20", false, "EXPENSE"),
                bill(77_000, "2026-12-20", true, "INCOME"), bill(55_000, "", true, "EXPENSE"));
        return s;
    }
    private static RecurringTransaction bill(long minor, String next, boolean enabled, String type) {
        RecurringTransaction r = new RecurringTransaction(); r.amountMinor = minor; r.currency = "UGX"; r.frequency = "MONTHLY";
        r.nextDate = next; r.enabled = enabled; r.type = type; return r;
    }

    @Test public void safeToSpendBreaksDownTheMonth() {
        OverviewState.SafeToSpend t = OverviewCalculator.compute(month(), "UGX", LocalDate.of(2026, 12, 1), TODAY, TODAY).safeToSpend;
        assertNotNull(t);
        assertEquals(610_000, t.available);       // 800,000 − 100,000 − 30,000 − 60,000
        assertEquals("disabled, income and undated schedules are left out", 150_000, t.billsStillDue);
        assertEquals("savings 100,000 − 30,000; debt 50,000 − 60,000 floors at 0", 70_000, t.reservesLeft);
        assertEquals(17, t.daysLeft);             // 15 … 31 December
        assertEquals(22_941, t.perDay);           // 390,000 ÷ 17, rounded down
    }

    @Test public void safeToSpendOnlyForThisMonthWithIncome() {
        assertNull("another period", OverviewCalculator.compute(month(), "UGX", LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30), TODAY).safeToSpend);
        FinanceViewModel.State noIncome = month(); noIncome.income = List.of();
        assertNull("no income recorded", OverviewCalculator.compute(noIncome, "UGX", LocalDate.of(2026, 12, 1), TODAY, TODAY).safeToSpend);
    }

    @Test public void safeToSpendGoesNegativeWhenThePlanIsOver() {
        FinanceViewModel.State s = month();
        s.recurring = List.of(bill(600_000, "2026-12-20", true, "EXPENSE"));
        OverviewState.SafeToSpend t = OverviewCalculator.compute(s, "UGX", LocalDate.of(2026, 12, 1), TODAY, TODAY).safeToSpend;
        assertEquals(-3_530, t.perDay);           // (610,000 − 600,000 − 70,000) ÷ 17 = −3,529.4 → rounded down
    }

    @Test public void walletCashUsesActiveLiquidWalletsOfTheCurrency() {
        FinanceViewModel.State s = month();
        Account cash = new Account(); cash.id = 1; cash.currency = "UGX"; cash.openingBalanceMinor = 200_000;
        Account saved = new Account(); saved.id = 2; saved.currency = "UGX"; saved.openingBalanceMinor = 900_000; saved.liquid = false;
        Account dollars = new Account(); dollars.id = 3; dollars.currency = "USD"; dollars.openingBalanceMinor = 5_000;
        s.accounts = List.of(cash, saved, dollars);
        LedgerTransaction paid = expense(9, 45_000, "2026-12-14", null); paid.accountId = 1L;
        s.transactions = List.of(paid);
        OverviewState o = OverviewCalculator.compute(s, "UGX", LocalDate.of(2026, 12, 1), TODAY, TODAY);
        assertTrue(o.hasWallets);
        assertEquals(155_000, o.walletCash);
        assertFalse(OverviewCalculator.compute(month(), "UGX", LocalDate.of(2026, 12, 1), TODAY, TODAY).hasWallets);
    }
}
