package com.example.financebuddy.data;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.FinanceRepository.Allocation;
import com.example.financebuddy.data.entity.*;
import java.util.*;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** P1.2: the user's decisions for new money are saved together or not at all; paying moves money, reserving does not. */
@RunWith(AndroidJUnit4.class)
public class AllocateRepositoryTest {
    private FinanceDatabase db;
    private FinanceRepository repository;
    private FinanceDao dao;
    private long bank, momo, land, friend, salary;

    @Before public void open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FinanceDatabase.class).allowMainThreadQueries().build();
        repository = new FinanceRepository(db);
        dao = db.dao();
        bank = wallet("Bank", Account.BANK, 0);
        momo = wallet("MoMo", Account.MOBILE_MONEY, 100_000);
        Income i = new Income(); i.amountMinor = 1_200_000; i.currency = "UGX"; i.date = "2027-01-28"; i.source = "Salary"; i.accountId = bank;
        salary = repository.saveIncome(i);
        SavingsGoal g = new SavingsGoal(); g.name = "Land"; g.currency = "UGX"; g.targetMinor = 5_000_000; g.targetDate = "2027-12-31";
        land = repository.createGoal(g);
        Debt d = new Debt(); d.creditor = "Friend"; d.currency = "UGX"; d.originalMinor = 150_000; d.outstandingMinor = 150_000; d.deadline = "2027-06-30";
        friend = repository.createDebt(d);
    }
    @After public void close() { db.close(); }

    private long wallet(String name, String type, long opening) {
        Account a = new Account(); a.name = name; a.type = type; a.currency = "UGX"; a.openingDate = "2027-01-01"; a.openingBalanceMinor = opening;
        return repository.saveAccount(a);
    }
    private long balance(long wallet) {
        return WalletMath.balances(dao.getAccounts(), dao.getIncome(), dao.getTransactions(), dao.getDebtPayments(), dao.getTransfers()).get(wallet);
    }

    /** The journey's step 9: reserve for land and transport in the bank, pay part of a debt from mobile money. */
    @Test public void reservingKeepsMoneyInPlaceAndPayingMovesIt() {
        repository.allocate(salary, "2027-01-28", Arrays.asList(
                Allocation.forGoal(bank, 200_000, land),
                Allocation.reserve(Reservation.BILL, bank, 60_000, null, "Transport"),
                Allocation.payDebt(momo, 50_000, friend)));
        assertEquals(1_200_000, balance(bank));                  // reserved, not moved
        assertEquals(260_000, dao.reservedIn(bank));
        assertEquals(940_000, WalletMath.free(balance(bank), dao.reservedIn(bank)));
        assertEquals(50_000, balance(momo));                     // paid out
        assertEquals(100_000, dao.getDebt(friend).outstandingMinor);
        assertEquals(200_000, dao.getGoal(land).currentMinor);
        for (Reservation r : dao.getReservations()) assertEquals(Long.valueOf(salary), r.incomeId);
        assertEquals(1, dao.getIncome().size());                 // no money invented
    }

    @Test public void tooLittleFreeMoneySavesNothing() {
        int before = dao.getReservations().size();
        try {
            repository.allocate(null, "2027-01-28", Arrays.asList(
                    Allocation.forGoal(bank, 100_000, land),                              // fine on its own
                    Allocation.reserve(Reservation.OTHER, momo, 60_000, null, "Rent"),    // fine on its own...
                    Allocation.payDebt(momo, 50_000, friend)));                           // ...but MoMo has only 100,000
            fail("Took more from MoMo than is free");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("is free in MoMo"));
        }
        assertEquals(before, dao.getReservations().size());
        assertEquals(150_000, dao.getDebt(friend).outstandingMinor);
        assertEquals(0, dao.getGoal(land).currentMinor);

        try { repository.allocate(null, "2027-01-28", Collections.singletonList(Allocation.reserve(Reservation.OTHER, bank, 1_000, null, " "))); fail("Unnamed purpose"); }
        catch (IllegalArgumentException expected) { assertEquals(before, dao.getReservations().size()); }
    }

    @Test public void moneySetAsideCanBeGivenBackButGoalMoneyGoesThroughTheGoal() {
        repository.allocate(salary, "2027-01-28", Arrays.asList(Allocation.forGoal(bank, 200_000, land), Allocation.reserve(Reservation.BILL, bank, 60_000, null, "Transport")));
        Reservation transport = null, goal = null;
        for (Reservation r : dao.getReservations()) if (Reservation.BILL.equals(r.purpose)) transport = r; else goal = r;
        repository.releaseReservation(transport.id, "");
        assertEquals(200_000, dao.reservedIn(bank));
        assertEquals(Reservation.VOID, dao.getReservation(transport.id).status);
        try { repository.releaseReservation(goal.id, ""); fail("Released goal money behind the goal's back"); }
        catch (IllegalArgumentException expected) { assertEquals(200_000, dao.getGoal(land).currentMinor); }
    }

    private long goal(String name, long target) {
        SavingsGoal g = new SavingsGoal(); g.name = name; g.currency = "UGX"; g.targetMinor = target; g.targetDate = "2027-12-31"; return repository.createGoal(g);
    }
    private void assertHeld(long goal, long amount) { assertEquals(amount, dao.getGoal(goal).currentMinor); assertEquals(amount, dao.reservedForGoal(goal)); }

    @Test public void savingPastTheTargetFillsTheNextGoalInTheSameWallet() {
        long laptop = goal("Laptop", 300_000), rich = wallet("Rich", Account.BANK, 9_000_000);
        repository.saveForGoal(land, 5_100_000, 0, "2027-01-28", "bonus", "s1", rich, rich);
        assertHeld(land, 5_000_000); assertHeld(laptop, 100_000);
        assertEquals(100_000, dao.reservedForGoalIn(laptop, rich));
        assertEquals("Extra from Land · bonus", dao.getReservationByReference("contribution:s1:1").notes);
        try { repository.saveForGoal(land, 50_000, 0, "2027-01-28", "", "s1", rich, rich); fail("same save twice"); } catch (RuntimeException expected) {}
        assertHeld(laptop, 100_000);                              // refused as a whole
        assertEquals(200_000, repository.saveForGoal(laptop, 400_000, 0, "2027-01-29", "", "s2", rich, rich).left);
        assertHeld(laptop, 300_000);                              // what no goal needs is not reserved
        try { repository.saveForGoal(land, 1, 0, "2027-01-29", "", "s3", rich, rich); fail("all full"); } catch (IllegalArgumentException expected) { assertEquals(FinanceRepository.ALL_GOALS_FULL, expected.getMessage()); }
    }
    @Test public void allocatingPastTheTargetSpillsOverAndOnlyNeedsWhatIsReserved() {
        long bike = goal("Bike", 100_000), laptop = goal("Laptop", 50_000);
        repository.recordSavingsContribution(land, 5_000_000, "2027-01-28", "", "full", momo);
        repository.allocate(salary, "2027-01-28", Collections.singletonList(Allocation.forGoal(bank, 2_000_000, bike)));   // more than the bank holds, but only 150,000 is needed
        assertHeld(bike, 100_000); assertHeld(laptop, 50_000);
        assertEquals(150_000, dao.reservedIn(bank));
        for (Reservation r : dao.getReservations()) if (r.accountId == bank) assertEquals(Long.valueOf(salary), r.incomeId);
    }
    @Test public void extraAlreadySavedMovesOnFromEachWallet() {
        long laptop = goal("Laptop", 300_000);
        repository.recordSavingsContribution(land, 100_000, "2027-01-28", "", "a", bank);
        repository.recordSavingsContribution(land, 5_300_000, "2027-01-28", "", "b", momo);
        repository.setGoalStatus(land, "COMPLETED");
        assertEquals(100_000, repository.moveExtra(land, "2027-01-29").left);
        assertHeld(land, 5_000_000); assertHeld(laptop, 300_000);
        assertEquals(100_000, dao.reservedForGoalIn(laptop, bank)); assertEquals(200_000, dao.reservedForGoalIn(laptop, momo));
        assertEquals("COMPLETED", dao.getGoal(land).status);
        try { repository.moveExtra(land, "2027-01-29"); fail("nothing extra"); } catch (IllegalArgumentException expected) {}
    }

    /** Salary is in the bank; saving moves it to the SACCO and keeps it there for the goals. */
    @Test public void savingMovesMoneyIntoTheSavingsWallet() {
        long sacco = wallet("SACCO", Account.SACCO, 0), id = goal("ID", 750_000), passport = goal("Passport", 250_000);
        repository.recordSavingsContribution(land, 5_000_000, "2027-01-28", "", "full", momo);
        repository.saveForGoal(id, 800_000, 2_000, "2027-01-28", "", "s1", bank, sacco);
        assertEquals(1_200_000 - 802_000, balance(bank)); assertEquals(800_000, balance(sacco)); assertEquals(800_000, dao.reservedIn(sacco));
        assertHeld(id, 750_000); assertHeld(passport, 50_000);
        assertEquals(1, dao.getTransfers().size()); assertEquals(2_000, dao.getTransactions().get(0).amountMinor);   // one transfer; only the fee is spending
        assertEquals(Long.valueOf(sacco), dao.getGoal(id).fundAccountId);
        try { repository.saveForGoal(passport, 200_000, 198_001, "2027-01-28", "", "s2", bank, sacco); fail("one shilling short with the fee"); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("is free in Bank")); }
        assertEquals(1, dao.getTransfers().size()); assertHeld(passport, 50_000);

        repository.withdrawFromGoal(id, 100_000, 0, "2027-01-29", "", "w1", sacco, bank);
        assertEquals(498_000, balance(bank)); assertEquals(700_000, balance(sacco)); assertHeld(id, 650_000); assertEquals(700_000, dao.reservedIn(sacco));
        for (Transfer t : dao.getTransfers()) if (t.fromAccountId == sacco) repository.voidTransfer(t.id, "mistake");
        assertEquals(398_000, balance(bank)); assertHeld(id, 750_000);                       // the withdrawal is undone
        for (Transfer t : dao.getTransfers()) if (t.fromAccountId == bank) repository.voidTransfer(t.id, "mistake");
        assertEquals(1_200_000, balance(bank)); assertEquals(0, balance(sacco)); assertHeld(id, 0); assertHeld(passport, 0);   // fee, transfer and saving all undone
    }
    @Test public void onlyWhatGoalsNeedIsMoved() {
        long sacco = wallet("SACCO", Account.SACCO, 0), id = goal("ID", 100_000);
        repository.recordSavingsContribution(land, 5_000_000, "2027-01-28", "", "full", momo);
        assertEquals(9_900_000, repository.saveForGoal(id, 10_000_000, 0, "2027-01-28", "", "s1", bank, sacco).left);
        assertEquals(1_100_000, balance(bank)); assertEquals(100_000, balance(sacco));
    }
    @Test public void allocatingMovesGoalMoneyInOneTransferPerPairOfWallets() {
        long sacco = wallet("SACCO", Account.SACCO, 0), id = goal("ID", 100_000);
        repository.allocate(salary, "2027-01-28", Arrays.asList(Allocation.forGoal(bank, sacco, 300_000, land), Allocation.forGoal(bank, sacco, 100_000, id), Allocation.reserve(Reservation.BILL, bank, 60_000, null, "Transport")));
        assertEquals(1, dao.getTransfers().size()); assertEquals(800_000, balance(bank)); assertEquals(400_000, balance(sacco));
        assertHeld(land, 300_000); assertHeld(id, 100_000); assertEquals(60_000, dao.reservedIn(bank));
        for (Reservation r : dao.getReservations()) assertEquals(Long.valueOf(salary), r.incomeId);
    }
}
