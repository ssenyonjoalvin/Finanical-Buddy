package com.example.financebuddy.data;

import android.content.Context;
import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import com.example.financebuddy.data.entity.*;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class FinanceDatabaseTest {
    private FinanceDatabase database;
    private FinanceRepository repository;
    private FinanceDao dao;

    @Before public void open() {
        Context context = ApplicationProvider.getApplicationContext();
        database = Room.inMemoryDatabaseBuilder(context, FinanceDatabase.class)
                .allowMainThreadQueries().build();
        repository = new FinanceRepository(database);
        dao = database.dao();
    }

    @After public void close() { database.close(); }

    @Test public void repaymentIsAtomicAndRejectsOverpayment() {
        Debt debt = new Debt();
        debt.creditor = "Bank";
        debt.originalMinor = 1000;
        debt.outstandingMinor = 1000;
        long id = dao.insertDebt(debt);
        repository.recordDebtPayment(id, 400, "2026-11-03", "partial");
        assertEquals(600, dao.getDebt(id).outstandingMinor);
        assertEquals(1, dao.getDebtPayments().size());
        try {
            repository.recordDebtPayment(id, 601, "2026-11-03", "invalid");
            fail("Overpayment accepted");
        } catch (IllegalArgumentException expected) { /* expected */ }
        assertEquals(600, dao.getDebt(id).outstandingMinor);
        assertEquals(1, dao.getDebtPayments().size());
    }

    @Test public void savingsContributionsAndWithdrawalsRemainConsistent() {
        SavingsGoal goal = new SavingsGoal();
        goal.name = "Emergency";
        goal.targetMinor = 1000;
        long id = dao.insertGoal(goal);
        repository.recordSavingsContribution(id, 700, "2026-11-03", "deposit");
        repository.recordSavingsContribution(id, -200, "2026-11-04", "withdrawal");
        assertEquals(500, dao.getGoal(id).currentMinor);
        try {
            repository.recordSavingsContribution(id, -501, "2026-11-05", "invalid");
            fail("Negative savings accepted");
        } catch (IllegalArgumentException expected) { /* expected */ }
        assertEquals(500, dao.getGoal(id).currentMinor);
        assertEquals(2, dao.getContributions().size());
    }

    @Test public void deletingUncategorizedBudgetPreservesTransaction() {
        Budget budget = new Budget();
        budget.name = "November";
        long id = dao.insertBudget(budget);
        LedgerTransaction expense = new LedgerTransaction();
        expense.budgetId = id;
        expense.amountMinor = 100;
        expense.date = "2026-11-03";
        long transactionId = dao.insertTransaction(expense);
        budget.id = id;
        dao.deleteBudget(budget);
        LedgerTransaction preserved = dao.getTransaction(transactionId);
        assertNotNull(preserved);
        assertNull(preserved.budgetId);
        assertEquals(100, preserved.amountMinor);
    }

    @Test public void archivingPreservesCategoriesAndBudgetHistory() {
        Budget budget = new Budget();
        budget.name = "Archive me";
        long id = dao.insertBudget(budget);
        BudgetCategory category = new BudgetCategory();
        category.budgetId = id;
        category.name = "Food";
        dao.insertCategory(category);
        repository.archiveBudget(id);
        assertEquals("ARCHIVED", dao.getBudget(id).status);
        assertEquals(1, dao.getCategories().size());
    }

    @Test public void duplicateDebtEventDoesNotApplyBalanceTwice() {
        Debt debt = new Debt();
        debt.originalMinor = 1000;
        debt.outstandingMinor = 1000;
        long id = dao.insertDebt(debt);
        repository.recordDebtPayment(id, 200, "2026-11-03", "first", "event-1");
        try {
            repository.recordDebtPayment(id, 200, "2026-11-03", "retry", "event-1");
            fail("Duplicate event accepted");
        } catch (android.database.sqlite.SQLiteConstraintException expected) { /* expected */ }
        assertEquals(800, dao.getDebt(id).outstandingMinor);
        assertEquals(1, dao.getDebtPayments().size());
    }

    @Test public void backupRoundTripRestoresAllRecordsAndRejectsCorruptInput() {
        Budget budget = new Budget();
        budget.name = "Backup budget";
        budget.startDate = "2026-11-01";
        budget.endDate = "2026-11-30";
        long id = dao.insertBudget(budget);
        Income income = new Income();
        income.budgetId = id;
        income.amountMinor = 500;
        income.date = "2026-11-03";
        dao.insertIncome(income);
        String backup = repository.exportBackup();
        Budget other = new Budget();
        other.name = "temporary";
        dao.insertBudget(other);
        repository.restoreBackup(backup);
        assertEquals(1, dao.getBudgets().size());
        assertEquals("Backup budget", dao.getBudgets().get(0).name);
        assertEquals(500, dao.getIncome().get(0).amountMinor);
        try {
            repository.restoreBackup("{\"formatVersion\":99}");
            fail("Invalid backup accepted");
        } catch (IllegalArgumentException expected) { /* expected */ }
        assertEquals(1, dao.getBudgets().size());
        assertEquals(1, dao.getIncome().size());
    }

    /** Simulates a future column: a backup written before the field existed must still restore,
     *  and the field takes the entity default. (Budget.description stands in for a new column.) */
    @Test public void olderBackupMayOmitFieldsIntroducedLater() throws Exception {
        Budget budget = new Budget();
        budget.name = "Old budget";
        budget.description = "will be dropped from the file";
        budget.startDate = "2026-11-01";
        budget.endDate = "2026-11-30";
        dao.insertBudget(budget);
        org.json.JSONObject backup = new org.json.JSONObject(repository.exportBackup());
        backup.getJSONArray("Budgets").getJSONObject(0).remove("description");
        FinanceBackup.FIELD_INTRODUCED_IN.put("Budget.description", FinanceBackup.CURRENT_FORMAT + 1);
        try {
            repository.restoreBackup(backup.toString());
        } finally {
            FinanceBackup.FIELD_INTRODUCED_IN.remove("Budget.description");
        }
        assertEquals("Old budget", dao.getBudgets().get(0).name);
        assertEquals(new Budget().description, dao.getBudgets().get(0).description);
    }

    /** A field that the backup's own format must contain is still required: truncated files are rejected
     *  and the existing data is untouched. */
    @Test public void missingRequiredFieldIsRejectedWithoutChangingData() throws Exception {
        Budget budget = new Budget();
        budget.name = "Keep me";
        budget.startDate = "2026-11-01";
        budget.endDate = "2026-11-30";
        dao.insertBudget(budget);
        org.json.JSONObject backup = new org.json.JSONObject(repository.exportBackup());
        backup.getJSONArray("Budgets").getJSONObject(0).remove("currency");
        try {
            repository.restoreBackup(backup.toString());
            fail("Backup without a required field was accepted");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("currency"));
        }
        assertEquals("Keep me", dao.getBudgets().get(0).name);
    }

    /** D3: deleting a used category would null categoryId on past expenses and rewrite reports. */
    @Test public void usedCategoryCannotBeDeletedButUnusedCanBe() {
        Budget budget = new Budget();
        budget.name = "December";
        budget.startDate = "2026-12-01";
        budget.endDate = "2026-12-31";
        long budgetId = dao.insertBudget(budget);
        BudgetCategory used = new BudgetCategory();
        used.budgetId = budgetId;
        used.name = "Transport";
        long usedId = dao.insertCategory(used);
        BudgetCategory unused = new BudgetCategory();
        unused.budgetId = budgetId;
        unused.name = "Gifts";
        long unusedId = dao.insertCategory(unused);
        LedgerTransaction taxi = new LedgerTransaction();
        taxi.clientReference = "taxi-1";
        taxi.budgetId = budgetId;
        taxi.categoryId = usedId;
        taxi.amountMinor = 2000;
        taxi.date = "2026-12-02";
        long taxiId = dao.insertTransaction(taxi);
        try {
            repository.deleteUnusedCategory(usedId);
            fail("A category with expenses was deleted");
        } catch (IllegalArgumentException expected) { /* expected */ }
        assertNotNull(dao.getCategory(usedId));
        assertEquals(Long.valueOf(usedId), dao.getTransaction(taxiId).categoryId);
        repository.deleteUnusedCategory(unusedId);
        assertNull(dao.getCategory(unusedId));
    }

    /** D4: the edit form holds a stale copy; saving it must not undo a contribution made meanwhile. */
    @Test public void goalEditKeepsBalanceRecordedWhileFormWasOpen() {
        SavingsGoal goal = new SavingsGoal();
        goal.name = "Laptop";
        goal.targetMinor = 1000;
        long id = dao.insertGoal(goal);
        SavingsGoal staleForm = dao.getGoal(id);            // form opened: balance 0
        repository.recordSavingsContribution(id, 1200, "2026-12-01", "bonus");
        staleForm.name = "New laptop";
        staleForm.targetMinor = 1500;
        repository.updateGoalDetails(staleForm);
        SavingsGoal saved = dao.getGoal(id);
        assertEquals("New laptop", saved.name);
        assertEquals(1200, saved.currentMinor);
        assertEquals("ACTIVE", saved.status);              // target raised above the balance
        assertEquals(0, repository.countBalanceMismatches());
    }

    @Test public void debtEditKeepsRepaymentRecordedWhileFormWasOpen() {
        Debt debt = new Debt();
        debt.creditor = "SACCO";
        debt.originalMinor = 1000;
        debt.outstandingMinor = 1000;
        long id = dao.insertDebt(debt);
        Debt staleForm = dao.getDebt(id);
        repository.recordDebtPayment(id, 1000, "2026-12-01", "paid off");
        staleForm.creditor = "Village SACCO";
        repository.updateDebtDetails(staleForm);
        Debt saved = dao.getDebt(id);
        assertEquals("Village SACCO", saved.creditor);
        assertEquals(0, saved.outstandingMinor);
        assertEquals("ACTIVE", saved.status);              // v9: paid off, waiting for the user's confirmation
        repository.confirmDebtPaid(id);
        assertEquals("COMPLETED", dao.getDebt(id).status);
        assertEquals(0, repository.countBalanceMismatches());
    }

    @Test public void balanceCheckDetectsCachedBalanceThatDisagreesWithHistory() {
        SavingsGoal goal = new SavingsGoal();
        goal.name = "Fees";
        goal.targetMinor = 1000;
        goal.currentMinor = 300;                            // no contribution explains this balance
        dao.insertGoal(goal);
        assertEquals(1, repository.countBalanceMismatches());
    }

    @Test public void backupIsCompact() {
        assertFalse("Backup should not be pretty-printed", repository.exportBackup().contains("\n  "));
    }

    @Test public void expenseCannotUseAnotherBudgetsCategoryOrCurrency() {
        Budget first = new Budget();
        first.startDate = "2026-11-01";
        first.endDate = "2026-11-30";
        long firstId = dao.insertBudget(first);
        Budget second = new Budget();
        second.startDate = first.startDate;
        second.endDate = first.endDate;
        long secondId = dao.insertBudget(second);
        BudgetCategory category = new BudgetCategory();
        category.budgetId = secondId;
        long categoryId = dao.insertCategory(category);
        LedgerTransaction expense = new LedgerTransaction();
        expense.budgetId = firstId;
        expense.categoryId = categoryId;
        expense.amountMinor = 100;
        expense.date = "2026-11-03";
        try {
            repository.saveTransaction(expense);
            fail("Cross-budget category accepted");
        } catch (IllegalArgumentException expected) { /* expected */ }
        expense.categoryId = null;
        expense.currency = "USD";
        try {
            repository.saveTransaction(expense);
            fail("Mixed currency accepted");
        } catch (IllegalArgumentException expected) { /* expected */ }
        assertEquals(0, dao.getTransactions().size());
    }

    @Test public void failedForeignKeyRestoreRollsBackReplacement() throws Exception {
        Budget budget = new Budget();
        budget.name = "Keep this budget";
        budget.startDate = "2026-11-01";
        budget.endDate = "2026-11-30";
        dao.insertBudget(budget);
        FinancialReminder reminder = new FinancialReminder();
        reminder.title = "Review";
        reminder.dueDate = "2026-11-03";
        dao.insertReminder(reminder);
        org.json.JSONObject backup = new org.json.JSONObject(repository.exportBackup());
        backup.getJSONArray("Reminders").getJSONObject(0).put("userId", 999999);
        try {
            repository.restoreBackup(backup.toString());
            fail("Broken foreign key accepted");
        } catch (RuntimeException expected) { /* expected */ }
        assertEquals(1, dao.getBudgets().size());
        assertEquals("Keep this budget", dao.getBudgets().get(0).name);
        assertEquals(1, dao.getReminders().size());
        assertNull(dao.getReminders().get(0).userId);
    }

    @Test public void incomeAllocationRollsBackWhenLaterBudgetRejectsCurrency() {
        Budget first = new Budget();
        first.startDate = "2026-11-01";
        first.endDate = "2026-11-30";
        long firstId = dao.insertBudget(first);
        Budget second = new Budget();
        second.currency = "USD";
        second.startDate = first.startDate;
        second.endDate = first.endDate;
        long secondId = dao.insertBudget(second);
        Income one = new Income();
        one.budgetId = firstId;
        one.source = "Salary";
        one.date = "2026-11-03";
        one.amountMinor = 100;
        Income two = new Income();
        two.budgetId = secondId;
        two.source = one.source;
        two.date = one.date;
        two.amountMinor = 200;
        try {
            repository.saveIncomeAllocations(java.util.Arrays.asList(one, two));
            fail("Mismatched budget currency accepted");
        } catch (IllegalArgumentException expected) { /* expected */ }
        assertTrue(dao.getIncome().isEmpty());
    }

    @Test public void restoreRejectsUnsupportedReminderSchedule() throws Exception {
        FinancialReminder reminder = new FinancialReminder();
        reminder.title = "Review";
        reminder.dueDate = "2026-11-03";
        dao.insertReminder(reminder);
        org.json.JSONObject backup = new org.json.JSONObject(repository.exportBackup());
        backup.getJSONArray("Reminders").getJSONObject(0).put("frequency", "EVERY_SECOND");
        try {
            repository.restoreBackup(backup.toString());
            fail("Unsupported reminder frequency accepted");
        } catch (IllegalArgumentException expected) { /* expected */ }
        assertEquals("ONCE", dao.getReminders().get(0).frequency);
    }
}
