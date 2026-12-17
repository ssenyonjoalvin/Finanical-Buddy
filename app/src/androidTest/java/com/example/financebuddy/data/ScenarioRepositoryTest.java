package com.example.financebuddy.data;

import android.content.Context;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class ScenarioRepositoryTest {
    private FinanceDatabase db;
    private ScenarioRepository repository;
    private ScenarioPlan plan;
    private ScenarioItem item;
    @Before public void open() {
        Context context = ApplicationProvider.getApplicationContext();
        db = Room.inMemoryDatabaseBuilder(context, FinanceDatabase.class).allowMainThreadQueries().build();
        repository = new ScenarioRepository(db);
        plan = new ScenarioPlan(); plan.name = "Working days"; plan.startDate = "2026-07-01"; plan.weekdays = 31; plan.monthlyDays = 22;
        repository.savePlan(plan);
        item = new ScenarioItem(); item.scenarioId = plan.id; item.name = "User-defined journey"; item.category = "User-defined travel";
        item.bestMinor = 12000; item.realisticMinor = 14000; item.worstMinor = 18000;
        repository.saveItem(item);
    }
    @After public void close() { db.close(); }
    @Test public void estimatesNeverCreateLedgerEntriesAndHistorySurvivesChanges() throws Exception {
        assertTrue(db.dao().getTransactions().isEmpty());
        assertEquals(2, repository.dao.revisions().size());
        item.realisticMinor = 15000; repository.saveItem(item);
        assertTrue(repository.dao.revisions().get(1).snapshot.contains("\"realisticMinor\":14000"));
        assertTrue(repository.dao.revisions().get(2).snapshot.contains("\"realisticMinor\":15000"));
        repository.remove(item.id);
        assertTrue(repository.dao.activeItems(plan.id).isEmpty());
        assertEquals(4, repository.dao.revisions().size());
    }
    private ScenarioItem add(String name) {
        ScenarioItem i = new ScenarioItem(); i.scenarioId = plan.id; i.name = name; i.category = "Test";
        i.bestMinor = 100; i.realisticMinor = 200; i.worstMinor = 300;
        repository.saveItem(i); return i;
    }
    private String names() {
        StringBuilder out = new StringBuilder();
        for (ScenarioItem i : repository.dao.activeItems(plan.id)) out.append(out.length() == 0 ? "" : ",").append(i.name);
        return out.toString();
    }
    @Test public void dragReorderSavesOneRevisionAndRejectsAStaleList() {
        ScenarioItem b = add("B"), c = add("C");
        int revisions = repository.dao.revisions().size();
        repository.reorder(plan.id, java.util.Arrays.asList(c.id, item.id, b.id));
        assertEquals("C,User-defined journey,B", names());
        assertEquals(revisions + 1, repository.dao.revisions().size());
        repository.reorder(plan.id, java.util.Arrays.asList(c.id, item.id, b.id));   // same order: no new revision
        assertEquals(revisions + 1, repository.dao.revisions().size());
        try { repository.reorder(plan.id, java.util.Arrays.asList(c.id, item.id)); fail(); }
        catch (IllegalArgumentException expected) { }
        assertEquals("C,User-defined journey,B", names());
    }
    @Test public void undoRemoveRestoresTheItemToItsPlace() {
        ScenarioItem b = add("B"); add("C");
        repository.remove(b.id);
        assertEquals("User-defined journey,C", names());
        repository.restore(b.id);
        assertEquals("User-defined journey,B,C", names());
        repository.restore(b.id);                         // a second Undo changes nothing
        assertEquals("User-defined journey,B,C", names());
    }
    @Test public void quickCreateSavesPlanItemsAndIncomeTogetherOrNothing() {
        int plans = repository.dao.plans().size(), revisions = repository.dao.revisions().size();
        ScenarioPlan p = new ScenarioPlan(); p.name = "Work day"; p.startDate = "2027-01-01"; p.weekdays = 31;
        ScenarioItem a = new ScenarioItem(); a.name = "Boda"; a.category = "Transport"; a.bestMinor = 5000; a.realisticMinor = 7000; a.worstMinor = 10000;
        ScenarioItem b = new ScenarioItem(); b.name = "Lunch"; b.category = "Food"; b.realisticMinor = b.bestMinor = b.worstMinor = 8000;
        ScenarioIncome in = new ScenarioIncome(); in.name = "Expected income"; in.minMinor = in.typicalMinor = in.maxMinor = 800000;
        long id = repository.create(p, java.util.Arrays.asList(a, b), in);
        assertEquals(2, repository.dao.activeItems(id).size());
        assertEquals("Lunch", repository.dao.activeItems(id).get(1).name);
        assertEquals(1, repository.dao.incomes(id).size());
        assertEquals(revisions + 1, repository.dao.revisions().size());   // one version for the whole start
        assertTrue(db.dao().getTransactions().isEmpty());                 // estimates never become spending
        ScenarioPlan bad = new ScenarioPlan(); bad.name = "Bad"; bad.startDate = "2027-01-01";
        ScenarioItem broken = new ScenarioItem(); broken.name = ""; broken.category = "";
        try { repository.create(bad, java.util.Collections.singletonList(broken), (ScenarioIncome) null); fail(); }
        catch (IllegalArgumentException expected) { }
        assertEquals(plans + 1, repository.dao.plans().size());            // nothing half-saved
    }
    @Test public void restoringAnOldVersionMakesANewPlanAndLeavesTheOriginalAlone() {
        long firstWithItem = repository.dao.latestRevision(plan.id);          // the version with the journey at 14,000
        item.realisticMinor = 20000; repository.saveItem(item);
        long id = repository.restoreAsNew(firstWithItem, "Working days (old)");
        assertNotEquals(plan.id, id);
        assertEquals(14000, repository.dao.activeItems(id).get(0).realisticMinor);
        assertNotEquals(item.itemKey, repository.dao.activeItems(id).get(0).itemKey);   // a copy, not the same item
        assertEquals(20000, repository.dao.activeItems(plan.id).get(0).realisticMinor);  // the original is untouched
        assertEquals(ScenarioPlan.STANDALONE, repository.dao.plan(id).kind);
        assertTrue(db.dao().getTransactions().isEmpty());
    }
    @Test public void proposedBudgetMergesCategoriesAddsReservesAndWorksForAWhatIf() {
        ScenarioItem lunch = new ScenarioItem(); lunch.scenarioId = plan.id; lunch.name = "Lunch"; lunch.category = "user-defined TRAVEL";
        lunch.bestMinor = lunch.realisticMinor = lunch.worstMinor = 1000; repository.saveItem(lunch);
        long variant = repository.saveAsVariant(plan.id, "Cheaper journey",
                java.util.Collections.singletonList(com.example.financebuddy.domain.WhatIf.Delta.setItemAmount(item.itemKey, "ALL", 10000)), repository.dao.latestRevision(plan.id));
        repository.createBudget(variant, "REALISTIC", "2026-07-01", "2026-07-31", 500000, 50000, 0, repository.dao.latestRevision(variant));
        java.util.List<BudgetCategory> categories = db.dao().getCategories();
        assertEquals(2, categories.size());                                    // the two travel spellings became one
        java.util.Map<String, Long> limits = new java.util.HashMap<>();
        for (BudgetCategory c : categories) limits.put(c.name, c.limitMinor);
        assertEquals(Long.valueOf(22 * (10000 + 1000)), limits.get("User-defined travel"));   // July 2026: 22 working days, the what-if's 10,000
        assertEquals(Long.valueOf(50000), limits.get("Savings reserve"));
        assertTrue(db.dao().getTransactions().isEmpty());
        try { repository.createBudget(variant, "REALISTIC", "2026-07-01", "2026-07-31", 100, 0, 0, repository.dao.latestRevision(variant)); fail(); }
        catch (IllegalArgumentException expected) { }
    }
    @Test public void actualConfirmationIsAtomicIdempotentAndKeepsFrozenEstimate() {
        repository.recordActual(item.id, "REALISTIC", 14000, 16000, "2026-07-02", "", "confirmation-token", repository.dao.latestRevision(plan.id));
        repository.recordActual(item.id, "REALISTIC", 14000, 16000, "2026-07-02", "", "confirmation-token", repository.dao.latestRevision(plan.id));
        assertEquals(1, db.dao().getTransactions().size());
        assertEquals(1, repository.dao.actuals().size());
        item.realisticMinor = 17000; repository.saveItem(item); repository.remove(item.id);
        assertEquals(14000, repository.dao.actuals().get(0).estimatedMinor);
        LedgerTransaction transaction = db.dao().getTransactions().get(0);
        transaction.amountMinor = 15500;
        new FinanceRepository(db).saveTransaction(transaction);
        assertEquals(15500, db.dao().getTransaction(transaction.id).amountMinor);
        new FinanceRepository(db).voidTransaction(transaction.id, "Recorded by mistake");
        assertTrue(db.dao().getTransactions().isEmpty());                 // out of every total
        assertEquals("VOID", db.dao().getTransaction(transaction.id).status);
        assertEquals(1, repository.dao.actuals().size());                 // the link stays as history
    }
    @Test public void changedEstimateRejectsPostingWithoutPartialLedgerWrites() {
        item.realisticMinor = 15000; repository.saveItem(item);
        try { repository.recordActual(item.id, "REALISTIC", 14000, 16000, "2026-07-02", "", "stale-token", repository.dao.latestRevision(plan.id)); fail(); }
        catch (IllegalArgumentException expected) { }
        assertTrue(db.dao().getTransactions().isEmpty()); assertTrue(repository.dao.actuals().isEmpty());
    }
    @Test public void budgetConversionUsesProjectionsWithoutPostingTransactions() {
        repository.createBudget(plan.id, "REALISTIC", "2026-07-01", "2026-07-31", 500000, repository.dao.latestRevision(plan.id));
        Budget budget = db.dao().getBudgets().get(0);
        assertEquals(500000, budget.incomeMinor);
        assertEquals(308000, db.dao().getCategories().get(0).limitMinor);
        assertTrue(db.dao().getTransactions().isEmpty()); assertTrue(db.dao().getIncome().isEmpty());
        try { repository.createBudget(plan.id, "WORST", "2026-07-01", "2026-07-31", 1, repository.dao.latestRevision(plan.id)); fail(); }
        catch (IllegalArgumentException expected) { }
        assertEquals(1, db.dao().getBudgets().size());
    }
    @Test public void backupRoundTripIncludesPlansRevisionsAndActualLinks() {
        repository.recordActual(item.id, "REALISTIC", 14000, 16000, "2026-07-02", "", "backup-token", repository.dao.latestRevision(plan.id));
        String backup = FinanceBackup.exportData(db);
        FinanceBackup.restoreData(db, backup);
        assertEquals(1, repository.dao.plans().size()); assertEquals(1, repository.dao.items().size());
        assertEquals(2, repository.dao.revisions().size()); assertEquals(1, repository.dao.actuals().size());
        assertEquals(1, db.dao().getTransactions().size());
    }
    @Test public void reorderingAndRemovalPreserveSequentialPositions() {
        ScenarioItem second = new ScenarioItem(); second.scenarioId = plan.id; second.name = "Second expense"; second.category = "Category";
        repository.saveItem(second); repository.move(second.id, -1);
        assertEquals(second.id, repository.dao.activeItems(plan.id).get(0).id);
        repository.remove(second.id);
        assertEquals(0, repository.dao.activeItems(plan.id).get(0).position);
    }
    @Test public void staleBudgetConfirmationIsRejectedWithoutCreatingABudget() {
        long revision = repository.dao.latestRevision(plan.id);
        item.worstMinor = 19000; repository.saveItem(item);
        try { repository.createBudget(plan.id, "REALISTIC", "2026-07-01", "2026-07-31", 500000, revision); fail(); }
        catch (IllegalArgumentException expected) { }
        assertTrue(db.dao().getBudgets().isEmpty());
    }
}
