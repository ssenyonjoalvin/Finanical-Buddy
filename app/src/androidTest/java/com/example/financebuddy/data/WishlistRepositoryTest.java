package com.example.financebuddy.data;

import static org.junit.Assert.*;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.*;
import java.time.LocalDate;
import java.util.*;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

/** A wish never changes money by itself; buying one records exactly one real expense. */
@RunWith(AndroidJUnit4.class)
public class WishlistRepositoryTest {
    private FinanceDatabase db;
    private FinanceRepository repository;
    private FinanceDao dao;
    private long cash;

    @Before public void open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FinanceDatabase.class).allowMainThreadQueries().build();
        repository = new FinanceRepository(db); dao = db.dao();
        Account a = new Account(); a.name = "Cash"; a.type = Account.CASH; a.currency = "UGX"; a.openingDate = "2026-01-01"; a.openingBalanceMinor = 500_000;
        cash = repository.saveAccount(a);
    }
    @After public void close() { db.close(); }

    private long wish(String name, long cost) { WishlistItem w = new WishlistItem(); w.name = name; w.estimatedMinor = cost; return repository.saveWish(w); }
    private long balance() { return WalletMath.balances(dao.getAccounts(), dao.getIncome(), dao.getTransactions(), dao.getDebtPayments(), dao.getTransfers()).get(cash); }
    private LedgerTransaction expense(long amount) {
        LedgerTransaction t = new LedgerTransaction(); t.amountMinor = amount; t.currency = "UGX"; t.date = LocalDate.now().toString(); t.description = "Watch"; t.accountId = cash; return t;
    }
    private SavingsGoal goal(String name) { SavingsGoal g = new SavingsGoal(); g.name = name; g.currency = "UGX"; g.targetMinor = 150_000; g.targetDate = "2027-12-31"; return g; }

    @Test public void addingWishesChangesNoMoneyAndKeepsTheOrder() {
        long watch = wish("Watch", 150_000), cover = wish("Phone cover", 0), bike = wish("E-bike", 4_000_000);
        assertEquals(500_000, balance());
        repository.reorderWishes(Arrays.asList(bike, watch, cover));
        List<String> names = new ArrayList<>(); for (WishlistItem w : dao.getWishlist()) names.add(w.name);
        assertEquals(Arrays.asList("E-bike", "Watch", "Phone cover"), names);
        try { repository.reorderWishes(Arrays.asList(bike, watch)); fail("an order that misses an item"); } catch (IllegalArgumentException expected) { }
        try { wish("  ", 5); fail("a wish without a name"); } catch (IllegalArgumentException expected) { }
    }

    @Test public void buyingRecordsTheRealPriceOnceAndVoidingPutsItBack() {
        long watch = wish("Watch", 150_000);
        long paid = repository.buyWish(watch, expense(140_000));
        WishlistItem w = dao.getWishlistItem(watch);
        assertEquals(WishlistItem.PURCHASED, w.status); assertEquals(Long.valueOf(paid), w.transactionId); assertEquals(LocalDate.now().toString(), w.purchasedDate);
        assertEquals(360_000, balance());                                      // the real price, not the estimate
        try { repository.buyWish(watch, expense(140_000)); fail("bought twice"); } catch (IllegalArgumentException expected) { }
        assertEquals(360_000, balance());

        repository.voidTransaction(paid, "Returned it");
        w = dao.getWishlistItem(watch);
        assertEquals(WishlistItem.WANTED, w.status); assertNull(w.transactionId); assertEquals("", w.purchasedDate);
        assertEquals(500_000, balance());
    }

    @Test public void aRefusedExpenseLeavesTheItemWanted() {
        long watch = wish("Watch", 150_000);
        try { repository.buyWish(watch, expense(0)); fail("an expense of nothing"); } catch (IllegalArgumentException expected) { }
        assertEquals(WishlistItem.WANTED, dao.getWishlistItem(watch).status);
        assertTrue(dao.getTransactions().isEmpty());
    }

    @Test public void startSavingMakesOneLinkedGoal() {
        long watch = wish("Watch", 150_000), id = repository.startSavingFor(watch, goal("Watch"));
        assertEquals(WishlistItem.SAVING, dao.getWishlistItem(watch).status); assertEquals(Long.valueOf(id), dao.getWishlistItem(watch).goalId);
        assertEquals(500_000, balance());
        try { repository.startSavingFor(watch, goal("Watch again")); fail("a second goal"); } catch (IllegalArgumentException expected) { }
        assertEquals("nothing half saved", 1, dao.getGoals().size());
        WishlistItem edit = dao.getWishlistItem(watch); edit.name = "Smart watch"; edit.status = WishlistItem.WANTED; edit.goalId = null;
        repository.saveWish(edit);
        assertEquals("editing keeps the link", Long.valueOf(id), dao.getWishlistItem(watch).goalId);
        long paid = repository.buyWish(watch, expense(150_000)); repository.voidTransaction(paid, "Returned it");
        assertEquals("back to saving, not only wanted", WishlistItem.SAVING, dao.getWishlistItem(watch).status);
        repository.dropWish(watch);
        assertNotNull("the goal stays", dao.getGoal(id));
    }

    @Test public void backupKeepsABoughtItemAndASavedOne() throws Exception {
        repository.buyWish(wish("Watch", 150_000), expense(140_000)); repository.startSavingFor(wish("Bike", 150_000), goal("Bike"));
        String backup = repository.exportBackup(); repository.restoreBackup(backup);
        assertEquals(backup.replaceAll("\"exportedAt\":\\d+", ""), repository.exportBackup().replaceAll("\"exportedAt\":\\d+", ""));
        assertEquals(2, dao.getWishlist().size());
    }
}
