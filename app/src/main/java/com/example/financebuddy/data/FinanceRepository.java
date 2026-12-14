package com.example.financebuddy.data;

import android.content.Context;
import androidx.room.Room;
import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.RecurrenceEngine;
import java.time.LocalDate;
import java.util.Currency;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local-only persistence boundary. Call mutations through execute; LiveData delivers on main. */
public final class FinanceRepository {
    private static volatile FinanceRepository instance;
    public final FinanceDao dao;
    private final FinanceDatabase database;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    public FinanceRepository(Context context) {
        database = Room.databaseBuilder(context.getApplicationContext(), FinanceDatabase.class,
                "financebuddy.db").addMigrations(FinanceDatabase.MIGRATION_1_2, FinanceDatabase.MIGRATION_2_3, FinanceDatabase.MIGRATION_3_4, SchemaV5.MIGRATION_4_5).build();
        dao = database.dao();
    }

    FinanceRepository(FinanceDatabase database) {
        this.database = database;
        this.dao = database.dao();
    }

    public static FinanceRepository getInstance(Context context) {
        if (instance == null) synchronized (FinanceRepository.class) {
            if (instance == null) instance = new FinanceRepository(context);
        }
        return instance;
    }

    /**
     * Test seam: replaces the app-wide repository with an empty in-memory database, so UI tests
     * (and the workers they trigger) never read or change the user's real records.
     * Call before launching any Activity.
     */
    @androidx.annotation.VisibleForTesting
    public static FinanceRepository useInMemoryDatabaseForTesting(Context context) {
        synchronized (FinanceRepository.class) {
            instance = new FinanceRepository(Room.inMemoryDatabaseBuilder(context.getApplicationContext(),
                    FinanceDatabase.class).build());
            return instance;
        }
    }

    public void execute(Runnable action) { executor.execute(action); }

    /**
     * Saves the user-editable fields of a goal. The balance always comes from the database row read inside
     * this transaction, never from the edit form, so a contribution recorded while the form was open is kept.
     * Status is re-derived because the target may have changed.
     */
    public void updateGoalDetails(SavingsGoal edited) {
        database.runInTransaction(() -> {
            SavingsGoal goal = dao.getGoal(edited.id);
            if (goal == null) throw new IllegalArgumentException("This goal no longer exists");
            if (!goal.currency.equals(edited.currency)) throw new IllegalArgumentException("Create a new goal to change currency");
            goal.name = edited.name;
            goal.targetMinor = edited.targetMinor;
            goal.targetDate = edited.targetDate;
            goal.monthlyContributionMinor = edited.monthlyContributionMinor;
            goal.priority = edited.priority;
            goal.status = goal.currentMinor >= goal.targetMinor ? "COMPLETED" : "ACTIVE";
            goal.updatedAt = System.currentTimeMillis();
            dao.updateGoal(goal);
        });
    }

    /** Same rule for debts: outstandingMinor and status are owned by the repayment history, not the form. */
    public void updateDebtDetails(Debt edited) {
        database.runInTransaction(() -> {
            Debt debt = dao.getDebt(edited.id);
            if (debt == null) throw new IllegalArgumentException("This debt no longer exists");
            if (!debt.currency.equals(edited.currency) || debt.originalMinor != edited.originalMinor)
                throw new IllegalArgumentException("Original debt and currency cannot change after registration");
            debt.creditor = edited.creditor;
            debt.interestRateBasisPoints = edited.interestRateBasisPoints;
            debt.minimumPaymentMinor = edited.minimumPaymentMinor;
            debt.deadline = edited.deadline;
            debt.priority = edited.priority;
            debt.frequency = edited.frequency;
            debt.updatedAt = System.currentTimeMillis();
            dao.updateDebt(debt);
        });
    }

    /** Number of goals and debts whose cached balance no longer matches their history (0 when consistent). */
    public int countBalanceMismatches() {
        return dao.goalsWithBalanceMismatch().size() + dao.debtsWithBalanceMismatch().size();
    }

    /**
     * Deletes a category only if no expense or schedule uses it. Deleting a used category would set their
     * categoryId to NULL (ON DELETE SET NULL) and silently change past reports, so it is refused.
     */
    public void deleteUnusedCategory(long categoryId) {
        database.runInTransaction(() -> {
            BudgetCategory category = dao.getCategory(categoryId);
            if (category == null) return;
            int used = dao.countCategoryUsage(categoryId);
            if (used > 0) throw new IllegalArgumentException("\u201c" + category.name + "\u201d is used by " + used
                    + " expense or schedule record(s), so deleting it would change your history. Rename it or set its allocation to zero instead.");
            dao.deleteCategory(category);
        });
    }
    public ScenarioRepository scenarios() { return new ScenarioRepository(database); }
    public DailyScenarioRepository dailyScenarios() { return new DailyScenarioRepository(database); }

    /** Status of a schedule that stopped because it can no longer post (e.g. its budget ended). */
    public static final String NEEDS_ATTENTION = "NEEDS_ATTENTION";
    /** Status of a schedule with old missed entries that the user must review before they are recorded. */
    public static final String CATCH_UP = "CATCH_UP";
    /** Entries due longer ago than this are never posted silently (long absence, or an old backup restored). */
    public static final int CATCH_UP_DAYS = 31;

    /**
     * Materialize each due occurrence and advance its schedule in the same transaction.
     * Dates come from the schedule's anchor (see RecurrenceEngine), so month-end schedules never drift.
     * A schedule that cannot post is marked NEEDS_ATTENTION (never silently disabled); one with entries due
     * more than CATCH_UP_DAYS ago is marked CATCH_UP and waits for the user. A failure in one schedule does
     * not stop the others.
     *
     * @return names of schedules that newly need the user's attention, for a notification
     */
    public java.util.List<String> processRecurring(LocalDate today) {
        java.util.List<String> attention = new java.util.ArrayList<>();
        for (RecurringTransaction item : dao.getRecurringTransactions()) {
            if (!item.enabled || !"ACTIVE".equals(item.status)) continue;
            if (processSchedule(item.id, today, false) != Outcome.POSTED) attention.add(item.name);
        }
        return attention;
    }

    /** User approved recording every missed entry of a CATCH_UP schedule (after seeing the count and total). */
    public void postMissedEntries(long scheduleId, LocalDate today) {
        RecurringTransaction schedule = dao.getRecurringTransaction(scheduleId);
        if (schedule == null || !CATCH_UP.equals(schedule.status)) return;
        Outcome outcome;
        int passes = 0;
        do outcome = processSchedule(scheduleId, today, true);
        while (outcome == Outcome.MORE_DUE && ++passes < 100);   // 366 per transaction keeps each pass short
        if (outcome == Outcome.NEEDS_ATTENTION || outcome == Outcome.FAILED)
            throw new IllegalArgumentException("Some entries could not be recorded. Edit the schedule and try again.");
    }

    /** User chose not to record missed entries: jump to the first occurrence from today, posting nothing. */
    public void skipMissedEntries(long scheduleId, LocalDate today) {
        database.runInTransaction(() -> {
            RecurringTransaction schedule = dao.getRecurringTransaction(scheduleId);
            if (schedule == null || !CATCH_UP.equals(schedule.status)) return;
            LocalDate anchor = RecurrenceEngine.anchorOrDefault(schedule.anchorDate, LocalDate.parse(schedule.nextDate));
            schedule.anchorDate = anchor.toString();
            schedule.nextDate = RecurrenceEngine.nextOnOrAfter(anchor, schedule.frequency, today).toString();
            schedule.status = "ACTIVE";
            schedule.updatedAt = System.currentTimeMillis();
            dao.updateRecurringTransaction(schedule);
        });
    }

    private enum Outcome { POSTED, MORE_DUE, CATCH_UP, NEEDS_ATTENTION, FAILED }

    private Outcome processSchedule(long scheduleId, LocalDate today, boolean approvedCatchUp) {
        Outcome[] outcome = {Outcome.POSTED};
        try {
            database.runInTransaction(() -> {
                RecurringTransaction schedule = dao.getRecurringTransaction(scheduleId);
                if (schedule == null || !schedule.enabled) return;
                LocalDate due = LocalDate.parse(schedule.nextDate);
                LocalDate anchor = RecurrenceEngine.anchorOrDefault(schedule.anchorDate, due);
                schedule.anchorDate = anchor.toString();
                if (!approvedCatchUp && due.isBefore(today.minusDays(CATCH_UP_DAYS))) {
                    schedule.status = CATCH_UP;
                    outcome[0] = Outcome.CATCH_UP;
                }
                int processed = 0;
                while (outcome[0] == Outcome.POSTED && !due.isAfter(today)) {
                    if (processed++ == 366) { outcome[0] = Outcome.MORE_DUE; break; }
                    Budget budget = schedule.budgetId == null ? null : dao.getBudget(schedule.budgetId);
                    if (budget != null && (!"ACTIVE".equals(budget.status)
                            || due.toString().compareTo(budget.startDate) < 0
                            || due.toString().compareTo(budget.endDate) > 0
                            || !budget.currency.equals(schedule.currency))) {
                        schedule.enabled = false;
                        schedule.status = NEEDS_ATTENTION;
                        outcome[0] = Outcome.NEEDS_ATTENTION;
                        break;
                    }
                    String reference = "recurring:" + schedule.id + ":" + due;
                    if ("INCOME".equals(schedule.type)) {
                        Income income = new Income();
                        income.clientReference = reference;
                        income.budgetId = schedule.budgetId;
                        income.amountMinor = schedule.amountMinor;
                        income.currency = schedule.currency;
                        income.source = schedule.name;
                        income.date = due.toString();
                        income.frequency = schedule.frequency;
                        if (dao.getIncomeByReference(reference) == null) saveIncome(income);
                    } else if ("EXPENSE".equals(schedule.type)) {
                        LedgerTransaction expense = new LedgerTransaction();
                        expense.clientReference = reference;
                        expense.budgetId = schedule.budgetId;
                        expense.categoryId = schedule.categoryId;
                        expense.amountMinor = schedule.amountMinor;
                        expense.currency = schedule.currency;
                        expense.description = schedule.name;
                        expense.date = due.toString();
                        expense.recurring = true;
                        if (dao.getTransactionByReference(reference) == null) saveTransaction(expense);
                    } else throw new IllegalArgumentException("Unknown recurring entry type");
                    due = RecurrenceEngine.nextAfter(anchor, schedule.frequency, due);
                }
                if (approvedCatchUp && outcome[0] == Outcome.POSTED) schedule.status = "ACTIVE";
                schedule.nextDate = due.toString();
                schedule.updatedAt = System.currentTimeMillis();
                dao.updateRecurringTransaction(schedule);
            });
        } catch (RuntimeException error) {
            // The failed schedule's transaction rolled back; flag it and carry on with the rest.
            markNeedsAttention(scheduleId);
            return Outcome.FAILED;
        }
        // MORE_DUE only arises for approved catch-up; automatic runs stay within CATCH_UP_DAYS (< 366 entries).
        return outcome[0];
    }

    private void markNeedsAttention(long scheduleId) {
        database.runInTransaction(() -> {
            RecurringTransaction schedule = dao.getRecurringTransaction(scheduleId);
            if (schedule == null) return;
            schedule.enabled = false;
            schedule.status = NEEDS_ATTENTION;
            schedule.updatedAt = System.currentTimeMillis();
            dao.updateRecurringTransaction(schedule);
        });
    }


    public String exportBackup() { return FinanceBackup.exportData(database); }

    /** Caller must obtain explicit user confirmation before replacing all local records. */
    public void restoreBackup(String json) { FinanceBackup.restoreData(database, json); }

    public long saveIncome(Income income) {
        validateDate(income.date);
        validateCurrency(income.currency);
        if (income.amountMinor <= 0) throw new IllegalArgumentException("Income must be positive");
        final long[] id = new long[1];
        database.runInTransaction(() -> {
            validateBudgetRecord(income.budgetId, income.currency, income.date);
            income.updatedAt = System.currentTimeMillis();
            if (income.id == 0) id[0] = dao.insertIncome(income);
            else {
                if (dao.getIncome(income.id) == null) throw new IllegalArgumentException("Income no longer exists");
                dao.updateIncome(income);
                id[0] = income.id;
            }
        });
        return id[0];
    }

    /** Persist all parts of a single received income as one indivisible allocation. */
    public void saveIncomeAllocations(java.util.List<Income> allocations) {
        if (allocations == null || allocations.isEmpty())
            throw new IllegalArgumentException("Allocate income to at least one budget");
        Income first = allocations.get(0);
        if (first == null) throw new IllegalArgumentException("Income allocation is missing");
        java.util.Set<Long> budgets = new java.util.HashSet<>();
        long total = 0;
        for (Income part : allocations) {
            if (part == null || part.id != 0) throw new IllegalArgumentException("Only new income can be allocated");
            if (!java.util.Objects.equals(first.currency, part.currency)
                    || !java.util.Objects.equals(first.date, part.date)
                    || !java.util.Objects.equals(first.source, part.source)
                    || !java.util.Objects.equals(first.frequency, part.frequency))
                throw new IllegalArgumentException("Allocations must share income source, date, frequency and currency");
            if (!budgets.add(part.budgetId)) throw new IllegalArgumentException("Each budget can receive only one allocation");
            if (part.amountMinor <= 0) throw new IllegalArgumentException("Income allocations must be positive");
            total = Math.addExact(total, part.amountMinor);
        }
        database.runInTransaction(() -> {
            for (Income part : allocations) saveIncome(part);
        });
    }

    public long saveTransaction(LedgerTransaction expense) {
        validateDate(expense.date);
        validateCurrency(expense.currency);
        if (expense.amountMinor <= 0) throw new IllegalArgumentException("Expense must be positive");
        final long[] id = new long[1];
        database.runInTransaction(() -> {
            if (expense.id != 0 && database.dailyScenarioDao().linked(expense.id) != null)
                throw new IllegalArgumentException("Correct this expense in its daily checklist so the outcome and audit history stay consistent");
            validateBudgetRecord(expense.budgetId, expense.currency, expense.date);
            if (expense.categoryId != null) {
                BudgetCategory category = dao.getCategory(expense.categoryId);
                if (category == null || expense.budgetId == null || category.budgetId != expense.budgetId)
                    throw new IllegalArgumentException("Choose a category from this budget");
            }
            expense.updatedAt = System.currentTimeMillis();
            if (expense.id == 0) id[0] = dao.insertTransaction(expense);
            else {
                if (dao.getTransaction(expense.id) == null) throw new IllegalArgumentException("Expense no longer exists");
                ScenarioActual linked = database.scenarioDao().actualForTransaction(expense.id);
                if (linked != null) {
                    ScenarioItem item = database.scenarioDao().item(linked.itemId);
                    ScenarioPlan plan = database.scenarioDao().plan(item.scenarioId);
                    if (!plan.currency.equals(expense.currency)) throw new IllegalArgumentException("A scenario actual must keep its original currency");
                }
                dao.updateTransaction(expense);
                id[0] = expense.id;
            }
        });
        return id[0];
    }
    public void deleteTransaction(LedgerTransaction expense) {
        database.runInTransaction(() -> {
            if (database.dailyScenarioDao().linked(expense.id) != null)
                throw new IllegalArgumentException("Correct or reset this expense in its daily checklist before deleting it");
            dao.deleteTransaction(expense);
        });
    }

    private void validateBudgetRecord(Long budgetId, String currency, String date) {
        if (budgetId == null) return;
        Budget budget = dao.getBudget(budgetId);
        if (budget == null) throw new IllegalArgumentException("Budget no longer exists");
        if (!budget.currency.equals(currency)) throw new IllegalArgumentException("Currency must match the budget");
        if (!"ACTIVE".equals(budget.status)) throw new IllegalArgumentException("Choose an active budget");
        if (date.compareTo(budget.startDate) < 0 || date.compareTo(budget.endDate) > 0)
            throw new IllegalArgumentException("Transaction date must fall within the budget period");
    }

    /** Repayment and cached balance change either both commit or neither commits. */
    public void recordDebtPayment(long debtId, long amountMinor, String date, String notes) {
        recordDebtPayment(debtId, amountMinor, date, notes, java.util.UUID.randomUUID().toString());
    }

    public void recordDebtPayment(long debtId, long amountMinor, String date, String notes, String clientReference) {
        validateDate(date);
        if (amountMinor <= 0) throw new IllegalArgumentException("Payment must be positive");
        database.runInTransaction(() -> {
            Debt debt = dao.getDebt(debtId);
            if (debt == null) throw new IllegalArgumentException("Debt no longer exists");
            if (amountMinor > debt.outstandingMinor)
                throw new IllegalArgumentException("Payment exceeds outstanding debt");
            DebtPayment payment = new DebtPayment();
            if (clientReference == null || clientReference.trim().isEmpty())
                throw new IllegalArgumentException("Financial event reference is required");
            payment.clientReference = clientReference;
            payment.debtId = debtId;
            payment.budgetId = debt.budgetId;
            payment.amountMinor = amountMinor;
            payment.currency = debt.currency;
            payment.date = date;
            payment.notes = notes == null ? "" : notes;
            dao.insertDebtPayment(payment);
            debt.outstandingMinor = Math.subtractExact(debt.outstandingMinor, amountMinor);
            debt.status = debt.outstandingMinor == 0 ? "COMPLETED" : "ACTIVE";
            debt.updatedAt = System.currentTimeMillis();
            dao.updateDebt(debt);
        });
    }

    /** A negative amount is an explicit withdrawal; balances cannot become negative. */
    public void recordSavingsContribution(long goalId, long signedAmountMinor, String date, String notes) {
        recordSavingsContribution(goalId, signedAmountMinor, date, notes, java.util.UUID.randomUUID().toString());
    }

    public void recordSavingsContribution(long goalId, long signedAmountMinor, String date, String notes, String clientReference) {
        validateDate(date);
        if (signedAmountMinor == 0) throw new IllegalArgumentException("Contribution cannot be zero");
        database.runInTransaction(() -> {
            SavingsGoal goal = dao.getGoal(goalId);
            if (goal == null) throw new IllegalArgumentException("Goal no longer exists");
            long balance = Math.addExact(goal.currentMinor, signedAmountMinor);
            if (balance < 0) throw new IllegalArgumentException("Withdrawal exceeds savings balance");
            SavingsContribution contribution = new SavingsContribution();
            if (clientReference == null || clientReference.trim().isEmpty())
                throw new IllegalArgumentException("Financial event reference is required");
            contribution.clientReference = clientReference;
            contribution.goalId = goalId;
            contribution.budgetId = goal.budgetId;
            contribution.amountMinor = signedAmountMinor;
            contribution.currency = goal.currency;
            contribution.date = date;
            contribution.notes = notes == null ? "" : notes;
            dao.insertContribution(contribution);
            goal.currentMinor = balance;
            goal.status = balance >= goal.targetMinor ? "COMPLETED" : "ACTIVE";
            goal.updatedAt = System.currentTimeMillis();
            dao.updateGoal(goal);
        });
    }

    /** Archive instead of destroying budget references and historical reporting. */
    public void archiveBudget(long budgetId) {
        database.runInTransaction(() -> {
            Budget budget = dao.getBudget(budgetId);
            if (budget == null) throw new IllegalArgumentException("Budget no longer exists");
            budget.status = "ARCHIVED";
            budget.updatedAt = System.currentTimeMillis();
            dao.updateBudget(budget);
        });
    }

    /** Copy the plan and categories as one unit; financial history stays with its source. */
    public long duplicateBudget(long sourceId, String name, String startDate, String endDate) {
        if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("Budget name is required");
        validateDate(startDate);
        validateDate(endDate);
        if (endDate.compareTo(startDate) < 0) throw new IllegalArgumentException("End date must follow start date");
        final long[] result = new long[1];
        database.runInTransaction(() -> {
            Budget source = dao.getBudget(sourceId);
            if (source == null) throw new IllegalArgumentException("Source budget no longer exists");
            Budget copy = new Budget();
            copy.name = name.trim();
            copy.description = source.description;
            copy.userId = source.userId;
            copy.currency = source.currency;
            copy.period = source.period;
            copy.startDate = startDate;
            copy.endDate = endDate;
            copy.incomeMinor = source.incomeMinor;
            copy.savingsAllocationMinor = source.savingsAllocationMinor;
            copy.debtAllocationMinor = source.debtAllocationMinor;
            result[0] = dao.insertBudget(copy);
            for (BudgetCategory category : dao.getCategories()) {
                if (category.budgetId != sourceId) continue;
                BudgetCategory copiedCategory = new BudgetCategory();
                copiedCategory.budgetId = result[0];
                copiedCategory.name = category.name;
                copiedCategory.limitMinor = category.limitMinor;
                copiedCategory.allocationType = category.allocationType;
                copiedCategory.allocationPercentBasisPoints = category.allocationPercentBasisPoints;
                copiedCategory.status = category.status;
                dao.insertCategory(copiedCategory);
            }
        });
        return result[0];
    }

    public static void validateDate(String date) {
        if (date == null) throw new IllegalArgumentException("Date is required");
        try { LocalDate.parse(date); }
        catch (RuntimeException error) { throw new IllegalArgumentException("Use a valid YYYY-MM-DD date", error); }
    }

    public static void validateCurrency(String currency) {
        try {
            if (currency == null || Currency.getInstance(currency).getDefaultFractionDigits() < 0)
                throw new IllegalArgumentException("Select a supported currency");
        } catch (RuntimeException error) { throw new IllegalArgumentException("Select a valid currency", error); }
    }
}
