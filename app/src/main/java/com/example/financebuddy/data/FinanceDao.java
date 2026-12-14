package com.example.financebuddy.data;

import androidx.lifecycle.LiveData;
import androidx.room.*;
import com.example.financebuddy.data.entity.*;
import java.util.List;

/** All writes run on FinanceRepository's serial executor. Amounts are integer currency minor units. */
@Dao
public interface FinanceDao {
    @Query("SELECT * FROM users ORDER BY id DESC") LiveData<List<User>> observeUsers();
    @Query("SELECT * FROM users ORDER BY id DESC") List<User> getUsers();
    @Query("SELECT * FROM users WHERE id = :id") User getUser(long id);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertUser(User value);
    @Update void updateUser(User value);
    @Delete void deleteUser(User value);

    @Query("SELECT * FROM budgets ORDER BY id DESC") LiveData<List<Budget>> observeBudgets();
    @Query("SELECT * FROM budgets ORDER BY id DESC") List<Budget> getBudgets();
    @Query("SELECT * FROM budgets WHERE id = :id") Budget getBudget(long id);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertBudget(Budget value);
    @Update void updateBudget(Budget value);
    @Delete void deleteBudget(Budget value);

    @Query("SELECT * FROM budget_categories ORDER BY id DESC") LiveData<List<BudgetCategory>> observeCategories();
    @Query("SELECT * FROM budget_categories ORDER BY id DESC") List<BudgetCategory> getCategories();
    @Query("SELECT * FROM budget_categories WHERE id = :id") BudgetCategory getCategory(long id);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertCategory(BudgetCategory value);
    @Update void updateCategory(BudgetCategory value);
    @Delete void deleteCategory(BudgetCategory value);
    /** Expenses and schedules that reference a category. Used to refuse deletes that would rewrite history. */
    @Query("SELECT (SELECT COUNT(*) FROM ledger_transactions WHERE categoryId = :id)"
            + " + (SELECT COUNT(*) FROM recurring_transactions WHERE categoryId = :id)")
    int countCategoryUsage(long id);
    /** Goals whose cached balance differs from the sum of their contributions/withdrawals. */
    @Query("SELECT g.id FROM savings_goals g WHERE g.currentMinor !="
            + " (SELECT COALESCE(SUM(c.amountMinor), 0) FROM savings_contributions c WHERE c.goalId = g.id)")
    List<Long> goalsWithBalanceMismatch();
    /** Debts whose cached outstanding balance differs from original minus recorded payments. */
    @Query("SELECT d.id FROM debts d WHERE d.outstandingMinor != d.originalMinor -"
            + " (SELECT COALESCE(SUM(p.amountMinor), 0) FROM debt_payments p WHERE p.debtId = d.id)")
    List<Long> debtsWithBalanceMismatch();

    @Query("SELECT * FROM income ORDER BY id DESC") LiveData<List<Income>> observeIncome();
    @Query("SELECT * FROM income ORDER BY id DESC") List<Income> getIncome();
    @Query("SELECT * FROM income WHERE id = :id") Income getIncome(long id);
    @Query("SELECT * FROM income WHERE clientReference = :reference LIMIT 1") Income getIncomeByReference(String reference);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertIncome(Income value);
    @Update void updateIncome(Income value);
    @Delete void deleteIncome(Income value);

    @Query("SELECT * FROM ledger_transactions ORDER BY id DESC") LiveData<List<LedgerTransaction>> observeTransactions();
    @Query("SELECT * FROM ledger_transactions ORDER BY id DESC") List<LedgerTransaction> getTransactions();
    @Query("SELECT * FROM ledger_transactions WHERE id = :id") LedgerTransaction getTransaction(long id);
    @Query("SELECT * FROM ledger_transactions WHERE clientReference = :reference LIMIT 1") LedgerTransaction getTransactionByReference(String reference);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertTransaction(LedgerTransaction value);
    @Update void updateTransaction(LedgerTransaction value);
    @Delete void deleteTransaction(LedgerTransaction value);

    @Query("SELECT * FROM debts ORDER BY id DESC") LiveData<List<Debt>> observeDebts();
    @Query("SELECT * FROM debts ORDER BY id DESC") List<Debt> getDebts();
    @Query("SELECT * FROM debts WHERE id = :id") Debt getDebt(long id);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertDebt(Debt value);
    @Update void updateDebt(Debt value);
    @Delete void deleteDebt(Debt value);

    @Query("SELECT * FROM debt_payments ORDER BY id DESC") LiveData<List<DebtPayment>> observeDebtPayments();
    @Query("SELECT * FROM debt_payments ORDER BY id DESC") List<DebtPayment> getDebtPayments();
    @Query("SELECT * FROM debt_payments WHERE id = :id") DebtPayment getDebtPayment(long id);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertDebtPayment(DebtPayment value);
    // No update/delete for debt payments: history is append-only and outstandingMinor is derived from it.

    @Query("SELECT * FROM savings_goals ORDER BY id DESC") LiveData<List<SavingsGoal>> observeGoals();
    @Query("SELECT * FROM savings_goals ORDER BY id DESC") List<SavingsGoal> getGoals();
    @Query("SELECT * FROM savings_goals WHERE id = :id") SavingsGoal getGoal(long id);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertGoal(SavingsGoal value);
    @Update void updateGoal(SavingsGoal value);
    @Delete void deleteGoal(SavingsGoal value);

    @Query("SELECT * FROM savings_contributions ORDER BY id DESC") LiveData<List<SavingsContribution>> observeContributions();
    @Query("SELECT * FROM savings_contributions ORDER BY id DESC") List<SavingsContribution> getContributions();
    @Query("SELECT * FROM savings_contributions WHERE id = :id") SavingsContribution getContribution(long id);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertContribution(SavingsContribution value);
    // No update/delete for contributions: history is append-only and currentMinor is derived from it.

    @Query("SELECT * FROM recurring_transactions ORDER BY id DESC") LiveData<List<RecurringTransaction>> observeRecurringTransactions();
    @Query("SELECT * FROM recurring_transactions ORDER BY id DESC") List<RecurringTransaction> getRecurringTransactions();
    @Query("SELECT * FROM recurring_transactions WHERE id = :id") RecurringTransaction getRecurringTransaction(long id);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertRecurringTransaction(RecurringTransaction value);
    @Update void updateRecurringTransaction(RecurringTransaction value);
    @Delete void deleteRecurringTransaction(RecurringTransaction value);

    @Query("SELECT * FROM financial_reminders ORDER BY id DESC") LiveData<List<FinancialReminder>> observeReminders();
    @Query("SELECT * FROM financial_reminders ORDER BY id DESC") List<FinancialReminder> getReminders();
    @Query("SELECT * FROM financial_reminders WHERE id = :id") FinancialReminder getReminder(long id);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertReminder(FinancialReminder value);
    @Update void updateReminder(FinancialReminder value);
    @Delete void deleteReminder(FinancialReminder value);

}

