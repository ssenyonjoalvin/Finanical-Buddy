package com.example.financebuddy.ui.main;

import static org.junit.Assert.*;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.ui.FinanceViewModel;
import java.time.LocalDate;
import java.util.*;
import org.junit.Test;

public class ExpenseChecksTest {
    private static Budget budget(long id, String name, String currency, String start, String end, String status, long income) {
        Budget b = new Budget(); b.id = id; b.name = name; b.currency = currency; b.startDate = start; b.endDate = end; b.status = status; b.incomeMinor = income; return b;
    }
    private static BudgetCategory category(long id, long budget, String name, long limit) {
        BudgetCategory c = new BudgetCategory(); c.id = id; c.budgetId = budget; c.name = name; c.limitMinor = limit; return c;
    }
    private static LedgerTransaction spent(long id, Long budget, Long category, long minor, String date, Long wallet) {
        LedgerTransaction t = new LedgerTransaction(); t.id = id; t.budgetId = budget; t.categoryId = category; t.amountMinor = minor; t.date = date; t.accountId = wallet; return t;
    }
    private static Account wallet(long id, String name, String type, String currency, String status) {
        Account a = new Account(); a.id = id; a.name = name; a.type = type; a.currency = currency; a.status = status; return a;
    }
    private static Income income(long minor, String date) { Income i = new Income(); i.amountMinor = minor; i.currency = "UGX"; i.date = date; return i; }

    private static FinanceViewModel.State data() {
        FinanceViewModel.State d = new FinanceViewModel.State();
        d.budgets = List.of(budget(1, "December", "UGX", "2026-12-01", "2026-12-31", "ACTIVE", 500_000),
                budget(2, "Side business", "UGX", "2026-12-01", "2026-12-31", "ACTIVE", 100_000),
                budget(3, "November", "UGX", "2026-11-01", "2026-11-30", "ACTIVE", 500_000),
                budget(4, "Old", "UGX", "2026-12-01", "2026-12-31", "ARCHIVED", 0),
                budget(5, "Dollars", "USD", "2026-12-01", "2026-12-31", "ACTIVE", 0));
        BudgetCategory archived = category(16, 1, "Gym", 0); archived.status = "ARCHIVED";
        d.categories = List.of(category(11, 1, "Food", 100_000), category(12, 1, "Transport", 50_000), category(13, 2, "Food", 20_000),
                category(14, 3, "Rent", 0), category(15, 4, "Ghost", 0), archived, category(17, 1, "Airtime", 10_000));
        d.transactions = List.of(spent(101, 1L, 12L, 30_000, "2026-12-10", 7L), spent(102, 1L, 11L, 60_000, "2026-12-08", 8L),
                spent(103, 3L, 14L, 200_000, "2026-11-02", 7L));
        d.income = List.of(income(150_000, "2026-12-01"));
        d.accounts = List.of(wallet(7, "Cash", Account.CASH, "UGX", "ACTIVE"), wallet(8, "MTN MoMo", Account.MOBILE_MONEY, "UGX", "ACTIVE"),
                wallet(9, "Old wallet", Account.CASH, "UGX", "ARCHIVED"), wallet(10, "USD cash", Account.CASH, "USD", "ACTIVE"));
        return d;
    }

    @Test public void chipsComeFromBudgetsThatFitTheDateMostRecentlyUsedFirst() {
        List<String> labels = new ArrayList<>();
        for (ExpenseChecks.Choice c : ExpenseChecks.categories(data(), "UGX", "2026-12-16", 8)) labels.add(c.label + "/" + c.budget.id);
        // Transport used Dec 10, Food Dec 8, then unused by name; November, archived budget/category and USD left out;
        // "Food" is in two budgets, so both get the budget name
        assertEquals(Arrays.asList("Transport/1", "Food · December/1", "Airtime/1", "Food · Side business/2"), labels);
    }

    @Test public void chipsAreCapped() {
        assertEquals(2, ExpenseChecks.categories(data(), "UGX", "2026-12-16", 2).size());
    }

    @Test public void anUncategorizedExpenseJoinsABudgetOnlyWhenOneFits() {
        assertNull("two December budgets: do not guess", ExpenseChecks.onlyBudget(data(), "UGX", "2026-12-16"));
        assertEquals(3, ExpenseChecks.onlyBudget(data(), "UGX", "2026-11-20").id);
        assertNull(ExpenseChecks.onlyBudget(data(), "UGX", "2027-01-02"));
    }

    @Test public void defaultWalletIsTheOneUsedLast() {
        assertEquals(7, ExpenseChecks.defaultWallet(data(), "UGX").id);   // Dec 10 expense was from Cash
        FinanceViewModel.State d = data();
        d.transactions = List.of(spent(1, null, null, 5, "2026-12-01", 9L));   // last used wallet is archived
        assertEquals("falls back to the first cash wallet", 7, ExpenseChecks.defaultWallet(d, "UGX").id);
        d.accounts = List.of(wallet(8, "MTN MoMo", Account.MOBILE_MONEY, "UGX", "ACTIVE"));
        assertEquals(8, ExpenseChecks.defaultWallet(d, "UGX").id);
        assertNull(ExpenseChecks.defaultWallet(d, "KES"));
    }

    @Test public void noWarningsWhenItFits() {
        FinanceViewModel.State d = data();
        // enough recorded income that cash is not the problem: 1,000,000 − 290,000 spent so far
        d.income = List.of(income(1_000_000, "2026-11-01"));
        assertTrue(ExpenseChecks.warnings(d, "UGX", "2026-12-16", 5_000, d.budgets.get(0), d.categories.get(1), null).isEmpty());
    }

    @Test public void warnsAboutCategoryBudgetAndCashWithTheAmountOver() {
        FinanceViewModel.State d = data();
        // Transport: 30,000 spent of 50,000 → 25,000 more is 5,000 over
        List<ExpenseChecks.Warning> w = ExpenseChecks.warnings(d, "UGX", "2026-12-16", 25_000, d.budgets.get(0), d.categories.get(1), null);
        List<String> seen = new ArrayList<>();
        for (ExpenseChecks.Warning x : w) seen.add(x.kind + " " + x.name + " " + x.over);
        // cash up to Dec 16: 150,000 − (30,000 + 60,000 + 200,000) = −140,000 → the whole 25,000 is over
        assertEquals(Arrays.asList("1 Transport 5000", "2 UGX 25000"), seen);
        // Budget: 90,000 spent + 420,000 = 510,000 > 500,000 income → 10,000 over
        w = ExpenseChecks.warnings(d, "UGX", "2026-12-16", 420_000, d.budgets.get(0), null, null);
        assertEquals(ExpenseChecks.Warning.BUDGET, w.get(0).kind);
        assertEquals(10_000, w.get(0).over);
    }

    @Test public void editingTakesTheOldAmountOutFirst() {
        FinanceViewModel.State d = data();
        d.income = List.of(income(1_000_000, "2026-11-01"));
        LedgerTransaction old = d.transactions.get(0);   // Transport 30,000
        assertTrue("50,000 replaces 30,000: exactly at the limit", ExpenseChecks.warnings(d, "UGX", "2026-12-16", 50_000, d.budgets.get(0), d.categories.get(1), old).isEmpty());
    }

    @Test public void futureDatesAreNotAllowed() {
        LocalDate today = LocalDate.of(2026, 12, 16);
        assertTrue(ExpenseChecks.allowedDate(today, today));
        assertTrue(ExpenseChecks.allowedDate(today.minusDays(1), today));
        assertFalse(ExpenseChecks.allowedDate(today.plusDays(1), today));
    }
}
