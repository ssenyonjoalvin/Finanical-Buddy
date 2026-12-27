package com.example.financebuddy.data;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.*;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** v9: saving for a goal reserves money inside a wallet; backups keep the new records, and older backups convert like the migration. */
@RunWith(AndroidJUnit4.class)
public class ReservationRepositoryTest {
    private FinanceDatabase db;
    private FinanceRepository repository;
    private FinanceDao dao;
    private long bank, cash, land;

    @Before public void open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FinanceDatabase.class).allowMainThreadQueries().build();
        repository = new FinanceRepository(db);
        dao = db.dao();
        bank = wallet("Bank", Account.BANK, 300_000);
        cash = wallet("Cash", Account.CASH, 20_000);
        SavingsGoal g = new SavingsGoal(); g.name = "Land"; g.currency = "UGX"; g.targetMinor = 5_000_000; g.targetDate = "2027-12-31"; g.priority = 1;
        land = repository.createGoal(g);
    }
    @After public void close() { db.close(); }

    private long wallet(String name, String type, long opening) {
        Account a = new Account(); a.name = name; a.type = type; a.currency = "UGX"; a.openingDate = "2027-01-01"; a.openingBalanceMinor = opening;
        return repository.saveAccount(a);
    }
    private Map<Long, Long> balances() {
        return WalletMath.balances(dao.getAccounts(), dao.getIncome(), dao.getTransactions(), dao.getDebtPayments(), dao.getTransfers());
    }

    /** The brief's example: 300,000 in the bank, 200,000 of it for land. Nothing is counted twice and no money is invented. */
    @Test public void savingReservesMoneyInsideTheWallet() {
        repository.recordSavingsContribution(land, 200_000, "2027-01-05", "", "r1", bank);
        assertEquals(300_000, (long) balances().get(bank));                          // the bank still holds it all
        assertEquals(200_000, dao.reservedIn(bank));
        assertEquals(100_000, WalletMath.free(balances().get(bank), dao.reservedIn(bank)));
        assertEquals(200_000, dao.getGoal(land).currentMinor);
        assertEquals(200_000, dao.reservedForGoal(land));
        long total = 0; for (long b : balances().values()) total += b;
        assertEquals(320_000, total);                                                // total money unchanged by saving

        repository.recordSavingsContribution(land, -50_000, "2027-01-06", "", "r2", null);   // from where the goal's money is
        assertEquals(150_000, dao.reservedIn(bank));
        assertEquals(150_000, dao.getGoal(land).currentMinor);
        try {
            repository.recordSavingsContribution(land, -10_000, "2027-01-07", "", "r3", cash);
            fail("Released goal money from a wallet that holds none of it");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("kept in that wallet"));
        }
        assertEquals(150_000, dao.getGoal(land).currentMinor);
    }

    @Test public void backupKeepsReservationsWishlistAndPlans() throws Exception {
        repository.recordSavingsContribution(land, 200_000, "2027-01-05", "", "r1", bank);
        AnnualPlan plan = new AnnualPlan(); plan.year = 2027; plan.title = "My 2027 plan"; long planId = dao.insertAnnualPlan(plan);
        WishlistItem watch = new WishlistItem(); watch.name = "Watch"; watch.estimatedMinor = 150_000; watch.planId = planId; watch.addedDate = "2027-01-02";
        dao.insertWishlistItem(watch);
        String backup = repository.exportBackup();
        assertEquals(FinanceBackup.CURRENT_FORMAT, new JSONObject(backup).getInt("formatVersion"));
        repository.restoreBackup(backup);
        assertEquals(1, dao.getAnnualPlans().size());
        assertEquals("Watch", dao.getWishlist().get(0).name);
        assertEquals(200_000, dao.reservedIn(bank));
        assertEquals(300_000, (long) balances().get(bank));

        JSONObject broken = new JSONObject(backup);
        broken.getJSONArray("Reservations").getJSONObject(0).put("accountId", 999);
        try { repository.restoreBackup(broken.toString()); fail("Reservation on a missing wallet accepted"); }
        catch (IllegalArgumentException expected) { /* records kept */ }
        assertEquals(200_000, dao.reservedIn(bank));
    }

    /**
     * A format-8 backup comes from the old rule: the contribution took 200,000 out of the bank. Restoring it gives what the
     * migration gives: the bank keeps 100,000, a savings wallet holds 200,000, all of it reserved for the goal.
     */
    @Test public void olderBackupConvertsLikeTheMigration() throws Exception {
        SavingsContribution old = new SavingsContribution(); old.clientReference = "old-1"; old.goalId = land; old.amountMinor = 200_000;
        old.currency = "UGX"; old.date = "2026-12-20"; old.accountId = bank;
        dao.insertContribution(old);
        SavingsGoal g = dao.getGoal(land); g.currentMinor = 200_000; dao.updateGoal(g);
        JSONObject root = new JSONObject(repository.exportBackup());
        root.put("formatVersion", 8);
        root.remove("AnnualPlans"); root.remove("WishlistItems"); root.remove("Reservations");
        strip(root.getJSONArray("Goals"), "description", "notes", "position", "planId", "fundAccountId");
        strip(root.getJSONArray("Debts"), "description", "borrowedDate", "position", "completedAt");
        strip(root.getJSONArray("ScenarioPlans"), "planType", "days");
        strip(root.getJSONArray("ScenarioItems"), "accountId");
        strip(root.getJSONArray("DailyRecords"), "accountId");
        repository.restoreBackup(root.toString());

        Account savings = null;
        for (Account a : dao.getAccounts()) if (Account.SAVINGS.equals(a.type)) savings = a;
        assertNotNull(savings);
        assertFalse(savings.liquid);
        Map<Long, Long> b = balances();
        assertEquals(100_000, (long) b.get(bank));
        assertEquals(200_000, (long) b.get(savings.id));
        assertEquals(200_000, dao.reservedForGoalIn(land, savings.id));
        assertEquals(Long.valueOf(savings.id), dao.getGoal(land).fundAccountId);
    }

    private static void strip(JSONArray rows, String... fields) throws Exception {
        for (int i = 0; i < rows.length(); i++) for (String f : fields) rows.getJSONObject(i).remove(f);
    }
}
