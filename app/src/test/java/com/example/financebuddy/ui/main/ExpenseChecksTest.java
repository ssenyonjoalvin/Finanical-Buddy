package com.example.financebuddy.ui.main;

import static org.junit.Assert.*;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.ui.FinanceViewModel;
import java.time.LocalDate;
import java.util.*;
import org.junit.Test;

public class ExpenseChecksTest {
    private static LedgerTransaction spent(long id, Long budget, Long category, long minor, String date, Long wallet) {
        LedgerTransaction t = new LedgerTransaction(); t.id = id; t.budgetId = budget; t.categoryId = category; t.amountMinor = minor; t.date = date; t.accountId = wallet; return t;
    }
    private static Account wallet(long id, String name, String type, String currency, String status) {
        Account a = new Account(); a.id = id; a.name = name; a.type = type; a.currency = currency; a.status = status; return a;
    }
    private static Income income(long minor, String date) { Income i = new Income(); i.amountMinor = minor; i.currency = "UGX"; i.date = date; return i; }

    private static FinanceViewModel.State data() {
        FinanceViewModel.State d = new FinanceViewModel.State();
        d.transactions = List.of(spent(101, 1L, 12L, 30_000, "2026-12-10", 7L), spent(102, 1L, 11L, 60_000, "2026-12-08", 8L),
                spent(103, 3L, 14L, 200_000, "2026-11-02", 7L));
        d.income = List.of(income(150_000, "2026-12-01"));
        d.accounts = List.of(wallet(7, "Cash", Account.CASH, "UGX", "ACTIVE"), wallet(8, "MTN MoMo", Account.MOBILE_MONEY, "UGX", "ACTIVE"),
                wallet(9, "Old wallet", Account.CASH, "UGX", "ARCHIVED"), wallet(10, "USD cash", Account.CASH, "USD", "ACTIVE"));
        return d;
    }

    private static Category global(long id, String name, String status) {
        Category c = new Category(); c.id = id; c.name = name; c.nameKey = name.toLowerCase(Locale.ROOT); c.status = status; return c;
    }

    @Test public void theDropDownOffersRecentCategoriesFirstWithoutABudget() {
        FinanceViewModel.State d = new FinanceViewModel.State();
        d.globalCategories = List.of(global(1, "Airtime", "ACTIVE"), global(2, "Food", "ACTIVE"), global(3, "Gym", "ARCHIVED"), global(4, "Boda", "ACTIVE"), global(5, "Transport", "ACTIVE"));
        LedgerTransaction a = spent(1, null, null, 5, "2026-12-08", null), b = spent(2, null, null, 5, "2026-12-10", null), c = spent(3, null, null, 5, "2026-12-01", null);
        a.globalCategoryId = 2L; b.globalCategoryId = 5L; c.globalCategoryId = 5L;
        d.transactions = List.of(a, b, c);
        List<String> names = new ArrayList<>();
        for (Category x : ExpenseChecks.categoryChoices(d)) names.add(x.name);
        assertEquals(Arrays.asList("Transport", "Food", "Airtime", "Boda"), names);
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

    @Test public void warnsOnlyAboutMoreThanTheCashRecorded() {
        FinanceViewModel.State d = data();
        // cash up to Dec 16: 150,000 − (30,000 + 60,000 + 200,000) is below zero → the whole 25,000 is over
        assertEquals(25_000, ExpenseChecks.overCash(d, "UGX", "2026-12-16", 25_000, null));
        d.income = List.of(income(300_000, "2026-11-01"));   // 10,000 left
        assertEquals(0, ExpenseChecks.overCash(d, "UGX", "2026-12-16", 10_000, null));
        assertEquals(5_000, ExpenseChecks.overCash(d, "UGX", "2026-12-16", 15_000, null));
    }

    @Test public void editingTakesTheOldAmountOutFirst() {
        FinanceViewModel.State d = data();
        d.income = List.of(income(300_000, "2026-11-01"));
        assertEquals("40,000 replaces 30,000", 0, ExpenseChecks.overCash(d, "UGX", "2026-12-16", 40_000, d.transactions.get(0)));
    }

    @Test public void futureDatesAreNotAllowed() {
        LocalDate today = LocalDate.of(2026, 12, 16);
        assertTrue(ExpenseChecks.allowedDate(today, today));
        assertTrue(ExpenseChecks.allowedDate(today.minusDays(1), today));
        assertFalse(ExpenseChecks.allowedDate(today.plusDays(1), today));
    }
}
