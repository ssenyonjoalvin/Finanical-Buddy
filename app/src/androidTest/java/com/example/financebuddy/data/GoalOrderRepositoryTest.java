package com.example.financebuddy.data;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.*;
import java.util.*;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** P1.3: goals keep the user's order, new goals go last, and a goal's usual wallet must be usable. */
@RunWith(AndroidJUnit4.class)
public class GoalOrderRepositoryTest {
    private FinanceDatabase db;
    private FinanceRepository repository;
    private FinanceDao dao;

    @Before public void open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FinanceDatabase.class).allowMainThreadQueries().build();
        repository = new FinanceRepository(db);
        dao = db.dao();
    }
    @After public void close() { db.close(); }

    private long goal(String name, Long wallet) {
        SavingsGoal g = new SavingsGoal(); g.name = name; g.currency = "UGX"; g.targetMinor = 500_000; g.targetDate = "2027-12-31"; g.fundAccountId = wallet;
        return repository.createGoal(g);
    }
    private long wallet(String name, String currency) {
        Account a = new Account(); a.name = name; a.type = Account.BANK; a.currency = currency; a.openingDate = "2027-01-01";
        return repository.saveAccount(a);
    }
    private List<String> names() { List<String> n = new ArrayList<>(); for (SavingsGoal g : dao.getGoals()) n.add(g.name); return n; }

    @Test public void newGoalsGoLastAndReorderingIsKept() {
        long laptop = goal("Laptop", null), land = goal("Land", null), bike = goal("Bike", null);
        assertEquals(Arrays.asList("Laptop", "Land", "Bike"), names());
        repository.reorderGoals(Arrays.asList(bike, laptop, land));
        assertEquals(Arrays.asList("Bike", "Laptop", "Land"), names());
        assertEquals(1, dao.getGoal(bike).priority);            // kept in step for older planners
        goal("Phone", null);
        assertEquals("Phone", names().get(3));
        try { repository.reorderGoals(Arrays.asList(bike, laptop)); fail("A goal was left out"); }
        catch (IllegalArgumentException expected) { assertEquals(Arrays.asList("Bike", "Laptop", "Land", "Phone"), names()); }
        try { repository.reorderGoals(Arrays.asList(bike, bike, land, laptop)); fail("A goal was listed twice"); }
        catch (IllegalArgumentException expected) { }
    }

    @Test public void theUsualWalletMustBeActiveAndInTheGoalsCurrency() {
        long bank = wallet("Bank", "UGX"), dollars = wallet("Dollars", "USD");
        long laptop = goal("Laptop", bank);
        assertEquals(Long.valueOf(bank), dao.getGoal(laptop).fundAccountId);
        try { goal("Trip", dollars); fail("Saved a UGX goal into a USD wallet"); } catch (IllegalArgumentException expected) { }
        SavingsGoal edited = dao.getGoal(laptop); edited.fundAccountId = null; edited.description = " For school "; edited.notes = "Before term";
        repository.updateGoalDetails(edited);
        SavingsGoal g = dao.getGoal(laptop);
        assertNull(g.fundAccountId);
        assertEquals("For school", g.description);
        assertEquals("Before term", g.notes);
    }
}
