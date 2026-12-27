package com.example.financebuddy.data;

import static org.junit.Assert.*;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.*;
import java.time.LocalDate;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;

/** v10: one category list, with or without budgets. In-memory database only. */
@RunWith(AndroidJUnit4.class)
public class CategoryRepositoryTest {
    private FinanceDatabase db;
    private FinanceRepository repository;
    private FinanceDao dao;

    @Before public void open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FinanceDatabase.class).addCallback(SchemaV10.SEED).allowMainThreadQueries().build();
        repository = new FinanceRepository(db); dao = db.dao();
    }
    @After public void close() { db.close(); }

    private long budget(String name) {
        Budget b = new Budget(); b.name = name; b.currency = "UGX"; b.incomeMinor = 500_000; b.startDate = "2026-12-01"; b.endDate = "2026-12-31";
        return repository.saveBudget(b);
    }
    private long limit(long budget, String name) {
        BudgetCategory c = new BudgetCategory(); c.budgetId = budget; c.name = name; c.limitMinor = 100_000; return repository.saveCategory(c);
    }
    private LedgerTransaction expense(Long budget, Long line, Long global) {
        LedgerTransaction t = new LedgerTransaction(); t.amountMinor = 5_000; t.currency = "UGX"; t.date = "2026-12-10";
        t.budgetId = budget; t.categoryId = line; t.globalCategoryId = global;
        return dao.getTransaction(repository.saveTransaction(t));
    }

    @Test public void startsWithTheStarterListAndNeverHoldsANameTwice() {
        assertEquals(Categories.STARTERS.size(), dao.getGlobalCategories().size());
        assertEquals(repository.addCategory("transport").id, repository.addCategory(" Transport  ").id);
        assertEquals(Categories.STARTERS.size(), dao.getGlobalCategories().size());
        try { repository.addCategory("  "); fail("empty name accepted"); } catch (IllegalArgumentException expected) { }
    }

    @Test public void anExpenseNeedsNoBudgetToHaveACategory() {
        Category boda = repository.addCategory("Boda");
        LedgerTransaction t = expense(null, null, boda.id);
        assertEquals("Boda", t.categoryNameSnapshot); assertNull(t.budgetId); assertNull(t.categoryId);
        try { expense(null, null, 9_999L); fail("missing category accepted"); } catch (IllegalArgumentException expected) { }
    }

    @Test public void theLimitDecidesTheCategorySoTheyNeverDisagree() {
        long food = limit(budget("December"), "Food"), other = repository.addCategory("Boda").id;
        LedgerTransaction t = expense(dao.getCategory(food).budgetId, food, other);
        assertEquals(dao.getCategory(food).globalCategoryId, t.globalCategoryId);
        assertEquals("Food", t.categoryNameSnapshot);
    }

    @Test public void aNewLimitCountsWhatTheBudgetAlreadyHolds() {
        long december = budget("December"), food = repository.addCategory("Food").id;
        long inside = expense(december, null, food).id, outside = expense(null, null, food).id;
        long line = limit(december, "food");
        assertEquals("Food", dao.getCategory(line).name);
        assertEquals(Long.valueOf(line), dao.getTransaction(inside).categoryId);
        assertNull("not in the budget: left alone", dao.getTransaction(outside).categoryId);
        assertEquals(1, dao.getAuditFor("ledger_transactions", inside).size());
        try { limit(december, " FOOD "); fail("second limit accepted"); } catch (IllegalArgumentException expected) { }
    }

    @Test public void renamingFollowsBudgetsPlansAndWhatIfChangesButNotHistory() {
        long line = limit(budget("December"), "Food"); long food = dao.getCategory(line).globalCategoryId;
        LedgerTransaction t = expense(dao.getCategory(line).budgetId, line, null);
        ScenarioRepository plans = repository.scenarios();
        ScenarioPlan p = new ScenarioPlan(); p.name = "Work day"; p.currency = "UGX"; p.startDate = "2026-12-01"; p.weekdays = 31; plans.savePlan(p);
        ScenarioItem lunch = new ScenarioItem(); lunch.scenarioId = p.id; lunch.name = "Lunch"; lunch.category = "food"; lunch.frequency = "DAILY"; lunch.bestMinor = lunch.realisticMinor = lunch.worstMinor = 4_000; plans.saveItem(lunch);
        ScenarioDelta cut = new ScenarioDelta(); cut.scenarioId = p.id; cut.type = "SCALE_ITEMS"; cut.targetKey = "category:food"; cut.payloadJson = "{\"bp\":\"8000\"}"; db.scenarioDao().insertDelta(cut);
        ScenarioDelta add = new ScenarioDelta(); add.scenarioId = p.id; add.position = 1; add.type = "ADD_ITEM"; add.payloadJson = "{\"category\":\"Food\"}"; db.scenarioDao().insertDelta(add);

        repository.renameCategory(food, "Meals");
        assertEquals("Meals", dao.getCategory(line).name);
        assertEquals("Meals", db.scenarioDao().item(lunch.id).category);
        assertEquals("category:Meals", db.scenarioDao().deltas(p.id).get(0).targetKey);
        assertTrue(db.scenarioDao().deltas(p.id).get(1).payloadJson.contains("Meals"));
        assertEquals("recorded under the old name", "Food", dao.getTransaction(t.id).categoryNameSnapshot);
        try { repository.renameCategory(food, "TRANSPORT"); fail("name already taken"); } catch (IllegalArgumentException expected) { }
        repository.renameCategory(food, "MEALS");   // only the capitals change
        assertEquals("MEALS", dao.getGlobalCategory(food).name);
    }

    @Test public void archivingKeepsRecordsAndAddingTheNameAgainBringsItBack() {
        long boda = repository.addCategory("Boda").id; long id = expense(null, null, boda).id;
        repository.setCategoryArchived(boda, true);
        assertEquals("ARCHIVED", dao.getGlobalCategory(boda).status);
        assertEquals(Long.valueOf(boda), dao.getTransaction(id).globalCategoryId);
        assertEquals(boda, repository.addCategory("boda").id);
        assertEquals("ACTIVE", dao.getGlobalCategory(boda).status);
    }

    /** Budgets are no longer on any screen: one from an old backup must not gather new bills unseen. */
    @Test public void aBillKeepsItsCategoryAndIsNotLinkedToAHiddenBudget() {
        LocalDate today = LocalDate.now();
        Budget b = new Budget(); b.name = "Now"; b.currency = "UGX"; b.incomeMinor = 500_000; b.startDate = today.minusDays(5).toString(); b.endDate = today.plusDays(5).toString();
        long budget = repository.saveBudget(b), line = limit(budget, "Rent"), rent = dao.getCategory(line).globalCategoryId;
        RecurringTransaction r = new RecurringTransaction(); r.name = "Rent"; r.amountMinor = 50_000; r.nextDate = today.toString(); r.anchorDate = r.nextDate; r.globalCategoryId = rent;
        repository.saveRecurring(r);
        repository.processRecurring(today);
        LedgerTransaction t = dao.getTransactions().get(0);
        assertNull(t.categoryId); assertNull(t.budgetId); assertEquals(Long.valueOf(rent), t.globalCategoryId);
    }

    @Test public void backupKeepsTheListAndAnOlderOneIsRebuiltFromTheBudgets() throws Exception {
        long december = budget("December"), line = limit(december, "Food"); expense(december, line, null);
        limit(budget("Side"), "food");
        repository.setCategoryArchived(repository.addCategory("Boda").id, true);
        String backup = repository.exportBackup();
        repository.restoreBackup(backup);
        assertEquals(backup.replaceAll("\"exportedAt\":\\d+", ""), repository.exportBackup().replaceAll("\"exportedAt\":\\d+", ""));

        JSONObject broken = new JSONObject(backup);
        broken.getJSONArray("Transactions").getJSONObject(0).put("globalCategoryId", 9_999);
        try { repository.restoreBackup(broken.toString()); fail("missing category accepted"); } catch (IllegalArgumentException expected) { }

        JSONObject old = new JSONObject(backup); old.put("formatVersion", 9); old.remove("GlobalCategories");
        for (String table : new String[]{"Categories", "Transactions", "RecurringTransactions"}) {
            JSONArray rows = old.getJSONArray(table);
            for (int i = 0; i < rows.length(); i++) rows.getJSONObject(i).remove("globalCategoryId");
        }
        repository.restoreBackup(old.toString());
        assertEquals("starters + Food", Categories.STARTERS.size() + 1, dao.getGlobalCategories().size());
        Set<Long> linked = new HashSet<>();
        for (BudgetCategory c : dao.getCategories()) linked.add(c.globalCategoryId);
        assertEquals("both budgets share one Food", 1, linked.size());
        assertEquals(linked.iterator().next(), dao.getTransactions().get(0).globalCategoryId);
        assertEquals(5_000, dao.getTransactions().get(0).amountMinor);
    }
}
