package com.example.financebuddy.data;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.FinanceMath;
import com.example.financebuddy.domain.ScenarioEngine;
import com.example.financebuddy.domain.Windows;
import java.time.LocalDate;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Stage 3.1 and schema v6: plan income lines, their history, copying from real sources, budget links, backup format 6. */
@RunWith(AndroidJUnit4.class)
public class ScenarioIncomeRepositoryTest {
    private FinanceDatabase db;
    private FinanceRepository finance;
    private ScenarioRepository plans;
    private ScenarioPlan plan;

    @Before public void open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), FinanceDatabase.class).allowMainThreadQueries().build();
        finance = new FinanceRepository(db);
        plans = finance.scenarios();
        plan = new ScenarioPlan(); plan.name = "Working day"; plan.startDate = "2027-01-01"; plan.weekdays = 31;
        plans.savePlan(plan);
        ScenarioItem lunch = new ScenarioItem(); lunch.scenarioId = plan.id; lunch.name = "Lunch"; lunch.category = "Food";
        lunch.bestMinor = 3000; lunch.realisticMinor = 4000; lunch.worstMinor = 6000;
        plans.saveItem(lunch);
    }
    @After public void close() { db.close(); }

    private ScenarioIncome salary(long min, long typical, long max) {
        ScenarioIncome line = new ScenarioIncome(); line.scenarioId = plan.id; line.name = " Salary "; line.byMonthDay = 25;
        line.minMinor = min; line.typicalMinor = typical; line.maxMinor = max; return line;
    }

    @Test public void incomeLinesDriveNetResultsAndAreVersioned() throws Exception {
        long id = plans.saveIncome(salary(600_000, 800_000, 1_000_000));
        ScenarioIncome saved = plans.dao.income(id);
        assertEquals("Salary", saved.name);
        ScenarioEngine.Projection january = ScenarioRepository.project(plan, plans.dao.activeItems(plan.id), plans.dao.incomes(plan.id),
                Windows.calendarMonth(LocalDate.parse("2027-01-15")));
        assertEquals(800_000 - 84_000, january.net(1));
        assertEquals(600_000 - 126_000, january.net(2));
        JSONArray versioned = new JSONObject(plans.dao.revisions().get(plans.dao.revisions().size() - 1).snapshot).getJSONArray("incomes");
        assertEquals(800_000, versioned.getJSONObject(0).getLong("typicalMinor"));

        String key = saved.incomeKey;
        saved.typicalMinor = 900_000; saved.maxMinor = 1_100_000; saved.incomeKey = "changed";
        plans.saveIncome(saved);
        assertEquals(key, plans.dao.income(id).incomeKey);                 // what-if changes keep pointing at it
        try { plans.saveIncome(salary(900_000, 800_000, 1_000_000)); fail("min > typical"); } catch (IllegalArgumentException expected) { }
        int versions = plans.dao.revisions().size();
        plans.removeIncome(id);
        assertTrue(plans.dao.incomes(plan.id).isEmpty());
        assertEquals(versions + 1, plans.dao.revisions().size());
        assertTrue(finance.dao.getIncome().isEmpty());                    // never touches recorded income
    }

    @Test public void proposalFromARealSourceUsesExpectationsOrRecentAmounts() {
        Income one = new Income(); one.amountMinor = 70_000; one.currency = "UGX"; one.date = "2026-11-06"; one.source = "Casual work";
        Income two = new Income(); two.amountMinor = 90_000; two.currency = "UGX"; two.date = "2026-11-13"; two.source = "Casual work";
        Income three = new Income(); three.amountMinor = 50_001; three.currency = "UGX"; three.date = "2026-11-20"; three.source = "Casual work";
        Income old = new Income(); old.amountMinor = 1; old.currency = "UGX"; old.date = "2026-01-01"; old.source = "Casual work";
        for (Income i : new Income[]{one, two, three, old}) finance.saveIncome(i);
        long source = finance.dao.getIncomeSources().get(0).id;
        ScenarioIncome proposal = plans.proposeFromSource(plan.id, source);
        assertEquals(0, proposal.id);                                      // unsaved: the user reviews it first
        assertEquals(50_001, proposal.minMinor); assertEquals(70_000, proposal.typicalMinor); assertEquals(90_000, proposal.maxMinor);   // 210,001 ÷ 3 half-up
        finance.saveIncomeSourceExpectations(source, "OTHER", 60_000, 75_000, 95_000);
        proposal = plans.proposeFromSource(plan.id, source);
        assertEquals(60_000, proposal.minMinor); assertEquals(75_000, proposal.typicalMinor); assertEquals(95_000, proposal.maxMinor);
        Income dollars = new Income(); dollars.amountMinor = 100; dollars.currency = "USD"; dollars.date = "2026-11-01"; dollars.source = "Freelance";
        finance.saveIncome(dollars);
        long usd = finance.dao.getIncomeSourceByName("Freelance", "USD").id;
        try { plans.proposeFromSource(plan.id, usd); fail("currency"); } catch (IllegalArgumentException expected) { }
    }

    @Test public void budgetFromAPlanRemembersWhereItCameFrom() {
        plans.saveIncome(salary(800_000, 800_000, 800_000));
        long revision = plans.dao.latestRevision(plan.id);
        plans.createBudget(plan.id, "REALISTIC", "2027-01-01", "2027-01-31", 800_000, revision);
        Budget budget = finance.dao.getBudgets().get(0);
        assertEquals(Long.valueOf(plan.id), budget.sourceScenarioId);
        assertEquals(Long.valueOf(revision), budget.sourceRevisionId);
        assertEquals("REALISTIC", budget.sourceCase);
        assertTrue(finance.dao.getTransactions().isEmpty());
    }

    @Test public void backupFormat6RoundTripsIncomeLinesVariantsAndLoanTerms() throws Exception {
        plans.saveIncome(salary(600_000, 800_000, 1_000_000));
        ScenarioPlan base = plans.dao.plan(plan.id); base.kind = ScenarioPlan.BASE; plans.savePlan(base);
        ScenarioPlan variant = new ScenarioPlan(); variant.name = "Rent 200k"; variant.startDate = "2027-01-01"; variant.weekdays = 31;
        variant.kind = ScenarioPlan.VARIANT; variant.baseScenarioId = plan.id; plans.savePlan(variant);
        ScenarioDelta delta = new ScenarioDelta(); delta.scenarioId = variant.id; delta.type = "ADD_ITEM"; delta.payloadJson = "{\"name\":\"Rent\"}";
        plans.dao.insertDelta(delta);
        Debt debt = new Debt(); debt.creditor = "SACCO"; debt.originalMinor = 1_000_000; debt.outstandingMinor = 1_000_000; finance.createDebt(debt);
        long debtId = finance.dao.getDebts().get(0).id;
        DebtTerms terms = new DebtTerms(); terms.debtId = debtId; terms.termCount = 2; terms.rateBasisPoints = 2400; terms.firstDueDate = "2027-01-31";
        finance.dao.insertDebtTerms(terms);
        DebtInstallment first = new DebtInstallment(); first.debtId = debtId; first.number = 1; first.dueDate = "2027-01-31"; first.principalMinor = 500_000; first.interestMinor = 20_000; first.balanceAfterMinor = 500_000;
        finance.dao.insertInstallments(java.util.Collections.singletonList(first));
        finance.recordDebtPayment(debtId, 100_000, "2026-12-10", "");

        String backup = finance.exportBackup();
        assertEquals(FinanceBackup.CURRENT_FORMAT, new JSONObject(backup).getInt("formatVersion"));
        finance.restoreBackup(backup);
        assertEquals(backup.replaceAll("\"exportedAt\":\\d+", ""), finance.exportBackup().replaceAll("\"exportedAt\":\\d+", ""));
        assertEquals(1, plans.dao.incomes(plan.id).size());
        assertEquals(1, plans.dao.deltas(variant.id).size());
        assertEquals(1, finance.dao.getInstallments(debtId).size());
        assertEquals(20_000, finance.dao.getDebtPayments().get(0).interestMinor);     // interest of installment 1 is paid first
        assertEquals(80_000, finance.dao.getDebtPayments().get(0).principalMinor);
    }

    /** A format-5 backup (plan with one fixed income) restores exactly like the v6 migration: one income line. */
    @Test public void format5BackupGetsAnIncomeLine() throws Exception {
        JSONObject root = new JSONObject(finance.exportBackup());
        root.put("formatVersion", 5);
        for (String table : new String[]{"ScenarioIncomes", "ScenarioDeltas", "DebtTerms", "DebtInstallments"}) root.remove(table);
        JSONObject savedPlan = root.getJSONArray("ScenarioPlans").getJSONObject(0);
        for (String field : new String[]{"kind", "baseScenarioId", "bufferMinor"}) savedPlan.remove(field);
        savedPlan.put("hasIncome", true); savedPlan.put("incomeMinor", 750_000);
        JSONArray budgets = root.getJSONArray("Budgets");
        for (int n = 0; n < budgets.length(); n++) for (String field : new String[]{"sourceScenarioId", "sourceRevisionId", "sourceCase"}) budgets.getJSONObject(n).remove(field);
        finance.restoreBackup(root.toString());
        ScenarioIncome line = plans.dao.incomes(plan.id).get(0);
        assertEquals(750_000, line.minMinor); assertEquals(750_000, line.typicalMinor); assertEquals(750_000, line.maxMinor);
        assertEquals(ScenarioIncome.MONTHLY, line.frequency); assertEquals(1, line.byMonthDay);
        ScenarioPlan restored = plans.dao.plan(plan.id);
        assertFalse(restored.hasIncome); assertEquals(0, restored.incomeMinor); assertEquals(ScenarioPlan.STANDALONE, restored.kind);
        finance.restoreBackup(finance.exportBackup());                    // restoring again does not add a second line
        assertEquals(1, plans.dao.incomes(plan.id).size());
    }
}
