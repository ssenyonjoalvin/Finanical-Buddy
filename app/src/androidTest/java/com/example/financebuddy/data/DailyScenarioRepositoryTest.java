package com.example.financebuddy.data;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.*;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class DailyScenarioRepositoryTest {
    private FinanceDatabase db;
    private ScenarioRepository scenarios;
    private DailyScenarioRepository daily;
    private ScenarioPlan plan;
    private ScenarioItem template;
    private long sessionId;
    @Before public void open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FinanceDatabase.class).allowMainThreadQueries().build();
        scenarios = new ScenarioRepository(db); daily = new DailyScenarioRepository(db);
        plan = new ScenarioPlan(); plan.name = "User's working day"; plan.startDate = "2026-07-01"; scenarios.savePlan(plan);
        template = new ScenarioItem(); template.scenarioId = plan.id; template.name = "User's journey"; template.category = "Travel";
        template.bestMinor = 1000; template.realisticMinor = 2000; template.worstMinor = 3000; scenarios.saveItem(template);
        sessionId = daily.start(plan.id, "2026-07-02", "REALISTIC", scenarios.dao.latestRevision(plan.id));
    }
    @After public void close() { db.close(); }
    private DailyScenarioItem item() { return daily.dao.items(sessionId).get(0); }
    private void outcome(DailyScenarioItem item, String status, long amount, Long transaction, boolean separate) {
        DailyScenarioItem current = daily.dao.item(item.id); ActualExpenseRecord r = daily.dao.record(item.id);
        daily.outcome(item.id, current.version, r.version, status, amount, status.equals("OTHER") ? "Custom outcome" : "", "User confirmed correction", false, transaction, separate);
    }
    private LedgerTransaction manual(long amount) {
        LedgerTransaction t = new LedgerTransaction(); t.description = template.name; t.currency = plan.currency; t.date = "2026-07-02"; t.amountMinor = amount;
        t.id = new FinanceRepository(db).saveTransaction(t); return t;
    }
    @Test public void sessionIsAnImmutableSnapshotAndSameDateReopensIt() {
        String snapshot = daily.dao.session(sessionId).sourceSnapshot;
        template.realisticMinor = 9000; template.name = "Changed template"; scenarios.saveItem(template);
        assertEquals(2000, item().plannedMinor); assertEquals("User's journey", item().name);
        assertEquals(snapshot, daily.dao.session(sessionId).sourceSnapshot);
        assertEquals(sessionId, daily.start(plan.id, "2026-07-02", "WORST", scenarios.dao.latestRevision(plan.id)));
        assertEquals(1, daily.dao.sessions().size()); assertTrue(db.dao().getTransactions().isEmpty());
    }
    /** D12 / acceptance 11: only items planned for the date are copied; a non-planned day is explained, not filled. */
    @Test public void checklistCopiesOnlyItemsPlannedForThatDate() {
        ScenarioPlan work = new ScenarioPlan(); work.name = "Work week"; work.startDate = "2026-07-01"; work.weekdays = 31; scenarios.savePlan(work);
        ScenarioItem taxi = new ScenarioItem(); taxi.scenarioId = work.id; taxi.name = "Taxi"; taxi.category = "Transport";
        taxi.bestMinor = taxi.realisticMinor = taxi.worstMinor = 2000; taxi.frequency = "DAILY"; scenarios.saveItem(taxi);
        ScenarioItem rent = new ScenarioItem(); rent.scenarioId = work.id; rent.name = "Rent"; rent.category = "Housing";
        rent.bestMinor = rent.realisticMinor = rent.worstMinor = 500000; rent.frequency = "MONTHLY"; scenarios.saveItem(rent);
        long revision = scenarios.dao.latestRevision(work.id);
        List<String> firstDay = new ArrayList<>();
        for (DailyScenarioItem i : daily.dao.items(daily.start(work.id, "2026-07-01", "REALISTIC", revision))) firstDay.add(i.name);
        assertEquals(Arrays.asList("Taxi", "Rent"), firstDay);                       // rent's day: 1st selected day of July
        List<DailyScenarioItem> tuesday = daily.dao.items(daily.start(work.id, "2026-07-07", "REALISTIC", revision));
        assertEquals(1, tuesday.size()); assertEquals("Taxi", tuesday.get(0).name);
        assertEquals(2, daily.dao.items(daily.start(work.id, "2026-08-03", "REALISTIC", revision)).size()); // 1 Aug is a Saturday, so rent is on Monday 3rd
        int before = daily.dao.sessions().size();
        try { daily.start(work.id, "2026-07-04", "REALISTIC", revision); fail("Saturday is not planned"); }
        catch (IllegalArgumentException expected) { assertTrue(expected.getMessage(), expected.getMessage().contains("not a planned day")); }
        try { daily.start(work.id, "2026-06-30", "REALISTIC", revision); fail("before the plan starts"); }
        catch (IllegalArgumentException expected) { assertTrue(expected.getMessage().contains("starts on 2026-07-01")); }
        assertEquals(before, daily.dao.sessions().size());                            // refused days leave nothing behind
    }
    // ---- one-step ticking (Home's checklist)
    private DailyScenarioRepository.Line line(ScenarioItem i, String date) { return new DailyScenarioRepository.Line(plan.id, date, i.id, null); }
    private long budget(String name, String limitFor, long limit) {
        FinanceRepository finance = new FinanceRepository(db);
        Budget b = new Budget(); b.name = name; b.currency = "UGX"; b.incomeMinor = 100000; b.startDate = "2026-07-01"; b.endDate = "2026-07-31"; b.id = finance.saveBudget(b);
        if (limitFor != null) { BudgetCategory c = new BudgetCategory(); c.budgetId = b.id; c.name = limitFor; c.limitMinor = limit; finance.saveCategory(c); }
        return b.id;
    }
    private LedgerTransaction posted() { LedgerTransaction one = null; for (LedgerTransaction t : db.dao().getTransactions()) if (t.status.equals("POSTED")) { assertNull("one expense only", one); one = t; } return one; }

    @Test public void theFirstTickStartsTheDayAndUntickingTakesTheExpenseBack() {
        assertNull(daily.dao.existing(plan.id, "2026-07-03"));
        daily.tick(line(template, "2026-07-03"), 2000, new DailyScenarioRepository.Choice());
        assertEquals(2000, posted().amountMinor); assertEquals("2026-07-03", posted().date);
        daily.untick(line(template, "2026-07-03"), false);
        assertNull(posted());
        daily.tick(line(template, "2026-07-03"), 1500, new DailyScenarioRepository.Choice());   // again, for less
        assertEquals(1500, posted().amountMinor);
        DailyScenarioItem i = daily.dao.items(daily.dao.existing(plan.id, "2026-07-03").id).get(0);
        assertEquals("PAID_LESS", daily.dao.record(i.id).status);
        daily.untick(line(template, "2026-07-03"), true);
        assertNull(posted()); assertEquals("SKIPPED", daily.dao.record(i.id).status);
        daily.tick(line(template, "2026-07-03"), 0, new DailyScenarioRepository.Choice());
        assertNull(posted()); assertEquals("FREE_OR_AVOIDED", daily.dao.record(i.id).status);
    }
    @Test public void twoItemsOfTheSameAmountCanBothBeTicked() {
        ScenarioItem home = new ScenarioItem(); home.scenarioId = plan.id; home.name = "Journey home"; home.category = "Travel";
        home.bestMinor = home.realisticMinor = home.worstMinor = 2000; scenarios.saveItem(home);
        daily.tick(line(template, "2026-07-03"), 2000, new DailyScenarioRepository.Choice());
        ScenarioItem saved = null; for (ScenarioItem i : scenarios.dao.activeItems(plan.id)) if (i.name.equals("Journey home")) saved = i;
        daily.tick(line(saved, "2026-07-03"), 2000, new DailyScenarioRepository.Choice());
        assertEquals(2, db.dao().getTransactions().size());
    }
    @Test public void aTickCountsInAnyBudgetWithALimitForItsCategory() {
        long july = budget("July", "travel", 50000); budget("Other", null, 0);   // case is ignored; the budget was not made from the plan
        daily.tick(line(template, "2026-07-03"), 2000, new DailyScenarioRepository.Choice());
        assertEquals(Long.valueOf(july), posted().budgetId);
        assertEquals("Travel", db.dao().getCategory(posted().categoryId).name);   // the limit joined the shared category
    }
    @Test public void severalFittingBudgetsAreNeverGuessedAndAChoiceIsKept() {
        budget("July", "Travel", 50000); long trip = budget("Trip", "Travel", 9000);
        daily.tick(line(template, "2026-07-03"), 2000, new DailyScenarioRepository.Choice());
        assertNull(posted().budgetId);
        daily.untick(line(template, "2026-07-03"), false);
        DailyScenarioRepository.Choice chosen = new DailyScenarioRepository.Choice(); chosen.budgetId = trip;
        daily.tick(line(template, "2026-07-03"), 2000, chosen);
        assertEquals(Long.valueOf(trip), posted().budgetId); assertNotNull(posted().categoryId);
    }
    @Test public void choosingNoBudgetKeepsItOutButStillNamesTheCategory() {
        budget("July", "Travel", 50000);
        DailyScenarioRepository.Choice none = new DailyScenarioRepository.Choice(); none.budgetId = DailyScenarioRepository.Choice.NO_BUDGET;
        daily.tick(line(template, "2026-07-03"), 2000, none);
        assertNull(posted().budgetId); assertNotNull(posted().globalCategoryId);
    }
    @Test public void aTickUsesTheChosenWalletAndCanMoveToAnother() {
        FinanceRepository finance = new FinanceRepository(db);
        Account momo = new Account(); momo.name = "MoMo"; momo.currency = "UGX"; momo.type = Account.MOBILE_MONEY; momo.openingDate = "2026-07-01"; momo.id = db.dao().insertAccount(momo);
        DailyScenarioRepository.Choice wallet = new DailyScenarioRepository.Choice(); wallet.accountId = momo.id;
        daily.tick(line(template, "2026-07-03"), 2000, new DailyScenarioRepository.Choice());
        assertNotEquals(Long.valueOf(momo.id), posted().accountId);
        daily.tick(line(template, "2026-07-03"), 2000, wallet);                 // the same payment, moved
        assertEquals(Long.valueOf(momo.id), posted().accountId);
    }

    @Test public void dayOnlyEditsAndUnplannedExpensesNeverChangeTemplate() {
        DailyScenarioItem i = item(); daily.editItem(i.id, i.version, "Different journey", "Daily category", 2500, "", "Route changed today");
        daily.addUnplanned(sessionId, "Unexpected purchase", "User category", "");
        assertEquals(2000, scenarios.dao.item(template.id).realisticMinor); assertEquals(2000, daily.dao.item(i.id).originalPlannedMinor);
        assertEquals(2500, daily.dao.item(i.id).plannedMinor); assertEquals(2, daily.dao.items(sessionId).size());
        DailyScenarioItem extra = daily.dao.items(sessionId).get(1); assertTrue(extra.unplanned); assertEquals(0, extra.plannedMinor);
        outcome(extra, "PAID_MORE", 500, null, false); assertEquals(1, db.dao().getTransactions().size());
    }
    @Test public void pendingFreeSkippedCancelledAndOtherZeroCreateNoPayments() {
        for (String status : Arrays.asList("PENDING", "FREE_OR_AVOIDED", "SKIPPED", "CANCELLED", "OTHER")) {
            outcome(item(), status, 0, null, false);
            assertTrue(db.dao().getTransactions().isEmpty()); assertNull(daily.dao.record(item().id).transactionId);
        }
    }
    @Test public void paymentCorrectionsUpdateOneTransactionAndAuditOldAmount() {
        outcome(item(), "PAID_LESS", 1000, null, false);
        long transactionId = daily.dao.record(item().id).transactionId;
        outcome(item(), "PAID_MORE", 3000, transactionId, false);
        assertEquals(1, db.dao().getTransactions().size()); assertEquals(3000, db.dao().getTransaction(transactionId).amountMinor);
        List<ExpenseAdjustmentHistory> history = daily.dao.history();
        assertTrue(history.get(history.size() - 1).beforeSnapshot.contains("\"actualMinor\":1000"));
        outcome(item(), "PENDING", 0, null, false);
        assertTrue(db.dao().getTransactions().isEmpty()); assertEquals("PENDING", daily.dao.record(item().id).status);
        assertEquals(4, daily.dao.history().size());
    }
    @Test public void manualPaymentLinksWithoutDuplicationAndIsRetainedWhenDetached() {
        LedgerTransaction t = manual(2000); outcome(item(), "PAID_AS_PLANNED", 2000, t.id, false);
        assertEquals(1, db.dao().getTransactions().size()); assertFalse(daily.dao.record(item().id).ownsTransaction);
        outcome(item(), "PAID_LESS", 1500, t.id, false);
        assertEquals(1500, db.dao().getTransaction(t.id).amountMinor);
        outcome(item(), "FREE_OR_AVOIDED", 0, null, false);
        assertEquals(1, db.dao().getTransactions().size()); assertNull(daily.dao.record(item().id).transactionId);
    }
    @Test public void potentialDuplicateRequiresLinkOrExplicitAdditionalPaymentConfirmation() {
        manual(2000);
        try { outcome(item(), "PAID_AS_PLANNED", 2000, null, false); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(1, db.dao().getTransactions().size()); assertEquals("PENDING", daily.dao.record(item().id).status);
        outcome(item(), "PAID_AS_PLANNED", 2000, null, true); assertEquals(2, db.dao().getTransactions().size());
    }
    @Test public void samePaymentCannotResolveTwoDailyItems() {
        LedgerTransaction t = manual(2000); outcome(item(), "PAID_AS_PLANNED", 2000, t.id, false);
        daily.addUnplanned(sessionId, "Extra item", "Travel", ""); DailyScenarioItem extra = daily.dao.items(sessionId).get(1);
        try { outcome(extra, "PAID_MORE", 2000, t.id, false); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals("PENDING", daily.dao.record(extra.id).status); assertEquals(1, db.dao().getTransactions().size());
    }
    @Test public void staleOutcomeCannotCreateDuplicatePayment() {
        DailyScenarioItem i = item(); ActualExpenseRecord r = daily.dao.record(i.id);
        outcome(i, "PAID_AS_PLANNED", 2000, null, false);
        try { daily.outcome(i.id, i.version, r.version, "PAID_AS_PLANNED", 2000, "", "", false, null, false); fail(); }
        catch (IllegalArgumentException expected) { }
        assertEquals(1, db.dao().getTransactions().size());
    }
    @Test public void linkedPaymentCannotBeEditedOrDeletedOutsideTheChecklist() {
        outcome(item(), "PAID_AS_PLANNED", 2000, null, false); LedgerTransaction t = db.dao().getTransactions().get(0);
        FinanceRepository finance = new FinanceRepository(db);
        try { finance.voidTransaction(t.id, "Entered twice"); fail(); } catch (IllegalArgumentException expected) { }
        t.amountMinor = 3000;
        try { finance.saveTransaction(t); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(2000, db.dao().getTransaction(t.id).amountMinor); assertEquals(2000, daily.dao.record(item().id).actualMinor);
    }
    @Test public void closedSessionCanBeCorrectedWithAReasonAndHistory() {
        daily.setClosed(sessionId, 0, true, "Reviewed day"); outcome(item(), "SKIPPED", 0, null, false);
        assertEquals("CLOSED", daily.dao.session(sessionId).status); assertEquals("SKIPPED", daily.dao.record(item().id).status);
        assertEquals(3, daily.dao.history().size());
        ActualExpenseRecord r = daily.dao.record(item().id);
        try { daily.outcome(item().id, item().version, r.version, "FREE_OR_AVOIDED", 0, "", "", false, null, false); fail(); }
        catch (IllegalArgumentException expected) { }
        assertEquals("SKIPPED", daily.dao.record(item().id).status);
    }
    @Test public void backupRoundTripPreservesSnapshotPaymentAndAuditAndRejectsInvalidLinks() throws Exception {
        outcome(item(), "PAID_AS_PLANNED", 2000, null, false);
        String backup = FinanceBackup.exportData(db); FinanceBackup.restoreData(db, backup);
        assertEquals(1, daily.dao.sessions().size()); assertEquals(2000, daily.dao.record(item().id).actualMinor); assertEquals(2, daily.dao.history().size());
        JSONObject corrupt = new JSONObject(backup); corrupt.getJSONArray("DailyRecords").getJSONObject(0).put("actualMinor", 1999);
        try { FinanceBackup.restoreData(db, corrupt.toString()); fail(); } catch (IllegalArgumentException expected) { }
        assertEquals(2000, daily.dao.record(item().id).actualMinor); assertEquals(1, db.dao().getTransactions().size());
    }
}
