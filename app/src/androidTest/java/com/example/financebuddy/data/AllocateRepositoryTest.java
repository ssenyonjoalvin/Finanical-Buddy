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
}
