package com.example.financebuddy.data;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.*;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** v9 rules: a debt completes only when the user confirms it is fully paid; a goal keeps the status the user set. */
@RunWith(AndroidJUnit4.class)
public class SettlementRepositoryTest {
    private FinanceDatabase db;
    private FinanceRepository repository;
    private FinanceDao dao;
    private long momo;

    @Before public void open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FinanceDatabase.class).allowMainThreadQueries().build();
        repository = new FinanceRepository(db);
        dao = db.dao();
        Account a = new Account(); a.name = "MoMo"; a.type = Account.MOBILE_MONEY; a.currency = "UGX"; a.openingDate = "2027-01-01"; a.openingBalanceMinor = 500_000;
        momo = repository.saveAccount(a);
    }
    @After public void close() { db.close(); }

    private long debt(String creditor, long amount) {
        Debt d = new Debt(); d.creditor = creditor; d.currency = "UGX"; d.originalMinor = amount; d.outstandingMinor = amount; d.deadline = "2027-06-30";
        return repository.createDebt(d);
    }

    @Test public void debtStaysOpenUntilTheUserConfirmsItIsPaid() {
        long friend = debt("Friend", 150_000);
        repository.recordDebtPayment(friend, 50_000, "2027-01-10", "", "p1", momo);
        try { repository.confirmDebtPaid(friend); fail("Completed a debt that still has a balance"); }
        catch (IllegalArgumentException expected) { assertEquals("ACTIVE", dao.getDebt(friend).status); }

        repository.recordDebtPayment(friend, 100_000, "2027-01-20", "", "p2", momo);   // settle in full
        Debt d = dao.getDebt(friend);
        assertEquals(0, d.outstandingMinor);
        assertEquals("ACTIVE", d.status);
        assertNull(d.completedAt);
        try { repository.recordDebtPayment(friend, 1, "2027-01-21", "", "p3", momo); fail("Paid more than was owed"); }
        catch (IllegalArgumentException expected) { /* nothing more to pay */ }

        repository.confirmDebtPaid(friend);
        d = dao.getDebt(friend);
        assertEquals("COMPLETED", d.status);
        assertNotNull(d.completedAt);
        boolean audited = false;
        for (AuditEntry e : dao.getAuditLog()) if ("debts".equals(e.entityTable) && e.entityId == friend && "COMPLETE".equals(e.action)) audited = true;
        assertTrue(audited);
    }

    @Test public void goalKeepsTheStatusTheUserSet() {
        SavingsGoal g = new SavingsGoal(); g.name = "Laptop"; g.currency = "UGX"; g.targetMinor = 100_000; g.targetDate = "2027-06-30"; g.status = "NOT_STARTED";
        long laptop = repository.createGoal(g);
        repository.recordSavingsContribution(laptop, 40_000, "2027-01-05", "", "s1", momo);
        assertEquals("ACTIVE", dao.getGoal(laptop).status);              // saving starts a goal that had not started

        repository.setGoalStatus(laptop, "PAUSED");
        repository.recordSavingsContribution(laptop, 60_000, "2027-01-06", "", "s2", momo);
        SavingsGoal saved = dao.getGoal(laptop);
        assertEquals(100_000, saved.currentMinor);                     // target reached...
        assertEquals("PAUSED", saved.status);                           // ...but the status stays the user's

        saved.name = "New laptop";
        repository.updateGoalDetails(saved);
        assertEquals("PAUSED", dao.getGoal(laptop).status);
        repository.setGoalStatus(laptop, "COMPLETED");
        assertEquals("COMPLETED", dao.getGoal(laptop).status);
        try { repository.setGoalStatus(laptop, "DONE"); fail("Unknown status accepted"); }
        catch (IllegalArgumentException expected) { assertEquals("COMPLETED", dao.getGoal(laptop).status); }
    }
}
