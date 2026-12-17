package com.example.financebuddy.data;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.BudgetPeriods;
import java.time.LocalDate;
import java.util.*;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** v7 rolling budget periods: per-period plans, closing freezes plan and spending, backups keep them. */
@RunWith(AndroidJUnit4.class)
public class BudgetPeriodRepositoryTest {
    private FinanceDatabase db;
    private FinanceRepository repository;
    private FinanceDao dao;
    private long budget, food, transport;

    @Before public void open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FinanceDatabase.class).allowMainThreadQueries().build();
        repository = new FinanceRepository(db);
        dao = db.dao();
        Budget b = new Budget(); b.name = "Household"; b.currency = "UGX"; b.period = "MONTHLY"; b.repeats = true;
        b.startDate = "2026-10-01"; b.endDate = "2026-10-15";   // a repeating budget's end follows from its kind
        b.incomeMinor = 1_000_000;
        budget = repository.saveBudget(b);
        food = category("Food", "FIXED", 300_000, 0);
        transport = category("Transport", "PERCENTAGE", 0, 1000);   // 10 % of the period's income
    }
    @After public void close() { db.close(); }

    private long category(String name, String type, long limit, int bp) {
        BudgetCategory c = new BudgetCategory(); c.budgetId = budget; c.name = name; c.allocationType = type; c.limitMinor = limit; c.allocationPercentBasisPoints = bp;
        return repository.saveCategory(c);
    }
    private void expense(long amount, String date, long category) {
        LedgerTransaction t = new LedgerTransaction(); t.amountMinor = amount; t.currency = "UGX"; t.date = date; t.description = "Test";
        t.paymentMethod = "Cash"; t.budgetId = budget; t.categoryId = category; repository.saveTransaction(t);
    }
    private Map<Long, Long> limits(String start) {
        Budget b = dao.getBudget(budget);
        BudgetPeriods.Period p = BudgetPeriodPlans.periodAt(b, LocalDate.parse(start));
        BudgetPeriod row = dao.getPeriod(budget, start);
        return BudgetPeriodPlans.limits(BudgetPeriodPlans.effective(b, p, row), dao.getCategories(), row, row == null ? Collections.emptyList() : dao.getPeriodCategories(row.id));
    }

    @Test public void aRepeatingBudgetCoversEveryMonthAndUsesItsOwnPlanUntilChanged() {
        assertEquals("2026-10-31", dao.getBudget(budget).endDate);
        expense(20_000, "2027-02-14", food);                        // months after the first period: allowed
        assertEquals(Long.valueOf(100_000), limits("2026-11-01").get(transport));
        repository.savePeriodPlan(budget, "2026-11-01", 1_200_000, 50_000, 0, Collections.singletonMap(food, 350_000L));
        Map<Long, Long> november = limits("2026-11-01");
        assertEquals(Long.valueOf(350_000), november.get(food));
        assertEquals(Long.valueOf(120_000), november.get(transport));   // the percentage follows November's income
        assertEquals(Long.valueOf(300_000), limits("2026-12-01").get(food));   // other months unchanged
        repository.resetPeriodPlan(budget, "2026-11-01");
        assertNull(dao.getPeriod(budget, "2026-11-01"));
        assertTrue(dao.getPeriodCategories().isEmpty());             // its limits went with it
    }

    @Test public void invalidPeriodPlansAreRefused() {
        try { repository.savePeriodPlan(budget, "2026-11-02", 1_000_000, 0, 0, Collections.emptyMap()); fail("not a period start"); }
        catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("start")); }
        try { repository.savePeriodPlan(budget, "2026-11-01", 350_000, 0, 0, Collections.singletonMap(food, 340_000L)); fail("over income"); }
        catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("more than its income")); }
        assertTrue(dao.getPeriods().isEmpty());
    }

    @Test public void closingFreezesPlanAndSpendingAndBlocksNewExpenses() throws Exception {
        expense(50_000, "2026-10-05", food);
        expense(30_000, "2026-11-02", food);                         // another period
        repository.closePeriod(budget, "2026-10-01");
        BudgetPeriod october = dao.getPeriod(budget, "2026-10-01");
        assertEquals(BudgetPeriod.CLOSED, october.status);
        JSONObject snapshot = new JSONObject(october.actualSnapshot);
        assertEquals(50_000, snapshot.getLong("spent"));
        assertEquals(50_000, snapshot.getJSONObject("categories").getLong(String.valueOf(food)));
        BudgetCategory c = dao.getCategory(food); c.limitMinor = 10; repository.saveCategory(c);   // the budget changes later…
        assertEquals(Long.valueOf(300_000), limits("2026-10-01").get(food));                     // …the closed month does not
        try { expense(1_000, "2026-10-20", food); fail("closed"); } catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("closed")); }
        try { repository.savePeriodPlan(budget, "2026-10-01", 1, 0, 0, Collections.emptyMap()); fail("closed"); } catch (IllegalArgumentException expected) { }
        try { repository.closePeriod(budget, BudgetPeriodPlans.periodAt(dao.getBudget(budget), LocalDate.now().plusMonths(1)).start.toString()); fail("not ended"); }
        catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("ended")); }
        repository.reopenPeriod(budget, "2026-10-01");
        assertEquals(BudgetPeriod.OPEN, dao.getPeriod(budget, "2026-10-01").status);
        assertEquals("", dao.getPeriod(budget, "2026-10-01").actualSnapshot);
        expense(1_000, "2026-10-20", food);                          // open again
    }

    @Test public void backupKeepsPeriodsAndRejectsAPeriodThatIsNotOne() throws Exception {
        repository.savePeriodPlan(budget, "2026-11-01", 1_200_000, 0, 0, Collections.singletonMap(food, 350_000L));
        repository.closePeriod(budget, "2026-10-01");
        String backup = repository.exportBackup();
        assertEquals(FinanceBackup.CURRENT_FORMAT, new JSONObject(backup).getInt("formatVersion"));
        repository.restoreBackup(backup);
        assertEquals(2, dao.getPeriods().size());
        assertEquals(1 + 2, dao.getPeriodCategories().size());       // November's food, October's two frozen limits
        assertTrue(dao.getBudget(budget).repeats);
        JSONObject root = new JSONObject(backup);
        root.getJSONArray("BudgetPeriods").getJSONObject(0).put("periodStart", "2026-10-02");
        try { repository.restoreBackup(root.toString()); fail("bad period"); } catch (IllegalArgumentException expected) { }
        assertEquals(2, dao.getPeriods().size());                     // nothing replaced
    }
}
