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

    @Query("SELECT * FROM categories ORDER BY nameKey") LiveData<List<Category>> observeGlobalCategories();
    @Query("SELECT * FROM categories ORDER BY nameKey") List<Category> getGlobalCategories();
    @Query("SELECT * FROM categories WHERE id = :id") Category getGlobalCategory(long id);
    @Query("SELECT * FROM categories WHERE nameKey = :key") Category getGlobalCategoryByKey(String key);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertGlobalCategory(Category value);
    @Update void updateGlobalCategory(Category value);
    @Query("UPDATE budget_categories SET name = :name, updatedAt = :now WHERE globalCategoryId = :id") void renameBudgetLines(long id, String name, long now);
    @Query("UPDATE ledger_transactions SET globalCategoryId = :global WHERE categoryId = :line") void moveExpenses(long line, long global);
    @Query("UPDATE recurring_transactions SET globalCategoryId = :global WHERE categoryId = :line") void moveSchedules(long line, long global);
    /** Expenses already in the budget with this category but no limit to count against. */
    @Query("SELECT * FROM ledger_transactions WHERE budgetId = :budget AND globalCategoryId = :global AND categoryId IS NULL AND status = 'POSTED'") List<LedgerTransaction> unlimitedExpenses(long budget, long global);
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

    /** Posted income only: voided rows stay in the table for history but count in no total (v5). */
    @Query("SELECT * FROM income WHERE status = 'POSTED' ORDER BY id DESC") LiveData<List<Income>> observeIncome();
    @Query("SELECT * FROM income WHERE status = 'POSTED' ORDER BY id DESC") List<Income> getIncome();
    @Query("SELECT * FROM income WHERE status = 'VOID' ORDER BY voidedAt DESC") LiveData<List<Income>> observeVoidedIncome();
    /** Every row including voided ones: backups only. */
    @Query("SELECT * FROM income ORDER BY id DESC") List<Income> getAllIncome();
    @Query("SELECT * FROM income WHERE id = :id") Income getIncome(long id);
    @Query("SELECT * FROM income WHERE clientReference = :reference LIMIT 1") Income getIncomeByReference(String reference);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertIncome(Income value);
    @Update void updateIncome(Income value);

    /** Posted expenses only: voided rows stay in the table for history but count in no total (v5). */
    @Query("SELECT * FROM ledger_transactions WHERE status = 'POSTED' ORDER BY id DESC") LiveData<List<LedgerTransaction>> observeTransactions();
    @Query("SELECT * FROM ledger_transactions WHERE status = 'POSTED' ORDER BY id DESC") List<LedgerTransaction> getTransactions();
    @Query("SELECT * FROM ledger_transactions WHERE status = 'VOID' ORDER BY voidedAt DESC") LiveData<List<LedgerTransaction>> observeVoidedTransactions();
    /** Every row including voided ones: backups only. */
    @Query("SELECT * FROM ledger_transactions ORDER BY id DESC") List<LedgerTransaction> getAllTransactions();
    @Query("SELECT * FROM ledger_transactions WHERE id = :id") LedgerTransaction getTransaction(long id);
    @Query("SELECT * FROM ledger_transactions WHERE clientReference = :reference LIMIT 1") LedgerTransaction getTransactionByReference(String reference);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertTransaction(LedgerTransaction value);
    /** Every statement import key in use, voided records included, so a voided import is not brought back (v8). */
    @Query("SELECT importKey FROM ledger_transactions WHERE importKey IS NOT NULL UNION ALL SELECT importKey FROM income WHERE importKey IS NOT NULL") List<String> importKeys();
    @Update void updateTransaction(LedgerTransaction value);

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

    @Query("SELECT * FROM savings_goals ORDER BY position, id") LiveData<List<SavingsGoal>> observeGoals();
    @Query("SELECT * FROM savings_goals ORDER BY position, id") List<SavingsGoal> getGoals();
    @Query("SELECT * FROM savings_goals WHERE id = :id") SavingsGoal getGoal(long id);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertGoal(SavingsGoal value);
    @Update void updateGoal(SavingsGoal value);
    /** What one save or withdrawal wrote: its own reference, and ":1", ":2"… for the goals its extra went to. */
    @Query("SELECT * FROM savings_contributions WHERE clientReference = :reference OR clientReference LIKE :reference || ':%' ORDER BY id") List<SavingsContribution> getContributionsByReference(String reference);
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

    // ---- v5: wallets, transfers, fee bands, income sources, audit log --------------------------------
    @Query("SELECT * FROM accounts ORDER BY currency, status, name") LiveData<List<Account>> observeAccounts();
    @Query("SELECT * FROM accounts ORDER BY currency, status, name") List<Account> getAccounts();
    @Query("SELECT * FROM accounts WHERE id = :id") Account getAccount(long id);
    @Query("SELECT * FROM accounts WHERE name = :name AND currency = :currency") Account getAccountByName(String name, String currency);
    @Insert long insertAccount(Account value);
    @Update void updateAccount(Account value);
    /** Rows of any money table pointing at the account; an account in use is archived, never deleted. */
    @Query("SELECT (SELECT COUNT(*) FROM ledger_transactions WHERE accountId = :id) + (SELECT COUNT(*) FROM income WHERE accountId = :id)"
            + " + (SELECT COUNT(*) FROM debt_payments WHERE accountId = :id) + (SELECT COUNT(*) FROM savings_contributions WHERE accountId = :id)"
            + " + (SELECT COUNT(*) FROM recurring_transactions WHERE accountId = :id) + (SELECT COUNT(*) FROM income_sources WHERE accountId = :id)"
            + " + (SELECT COUNT(*) FROM transfers WHERE fromAccountId = :id OR toAccountId = :id)") int countAccountUsage(long id);
    @Delete void deleteAccount(Account value);

    @Query("SELECT * FROM transfers ORDER BY date DESC, id DESC") LiveData<List<Transfer>> observeTransfers();
    @Query("SELECT * FROM transfers ORDER BY date DESC, id DESC") List<Transfer> getTransfers();
    @Query("SELECT * FROM transfers WHERE id = :id") Transfer getTransfer(long id);
    @Query("SELECT * FROM transfers WHERE clientReference = :reference LIMIT 1") Transfer getTransferByReference(String reference);
    @Query("SELECT * FROM transfers WHERE feeTransactionId = :transactionId LIMIT 1") Transfer getTransferByFee(long transactionId);
    @Insert long insertTransfer(Transfer value);
    @Update void updateTransfer(Transfer value);

    @Query("SELECT * FROM mobile_money_fee_bands ORDER BY provider, operation, currency, minAmountMinor") LiveData<List<MobileMoneyFeeBand>> observeFeeBands();
    @Query("SELECT * FROM mobile_money_fee_bands ORDER BY provider, operation, currency, minAmountMinor") List<MobileMoneyFeeBand> getFeeBands();
    @Insert long insertFeeBand(MobileMoneyFeeBand value);
    @Delete void deleteFeeBand(MobileMoneyFeeBand value);

    @Query("SELECT * FROM income_sources ORDER BY currency, name") LiveData<List<IncomeSource>> observeIncomeSources();
    @Query("SELECT * FROM income_sources ORDER BY currency, name") List<IncomeSource> getIncomeSources();
    @Query("SELECT * FROM income_sources WHERE id = :id") IncomeSource getIncomeSource(long id);
    @Query("SELECT * FROM income_sources WHERE name = :name AND currency = :currency") IncomeSource getIncomeSourceByName(String name, String currency);
    @Insert long insertIncomeSource(IncomeSource value);
    @Update void updateIncomeSource(IncomeSource value);

    @Query("SELECT * FROM audit_log ORDER BY id DESC") List<AuditEntry> getAuditLog();
    @Query("SELECT * FROM audit_log WHERE entityTable = :table AND entityId = :id ORDER BY id") List<AuditEntry> getAuditFor(String table, long id);
    @Insert long insertAudit(AuditEntry value);

    // v6: loan terms and installment schedules
    @Query("SELECT * FROM debt_terms ORDER BY debtId") LiveData<List<DebtTerms>> observeDebtTerms();
    @Query("SELECT * FROM debt_terms ORDER BY debtId") List<DebtTerms> getDebtTerms();
    @Query("SELECT * FROM debt_terms WHERE debtId = :debtId") DebtTerms getDebtTerms(long debtId);
    @Insert long insertDebtTerms(DebtTerms value);
    @Update void updateDebtTerms(DebtTerms value);
    @Query("SELECT * FROM debt_installments ORDER BY debtId, number") LiveData<List<DebtInstallment>> observeInstallments();
    @Query("SELECT * FROM debt_installments ORDER BY debtId, number") List<DebtInstallment> getInstallments();
    @Query("SELECT * FROM debt_installments WHERE debtId = :debtId ORDER BY number") List<DebtInstallment> getInstallments(long debtId);
    @Insert void insertInstallments(List<DebtInstallment> values);

    // v7: budget periods
    @Query("SELECT * FROM budget_periods ORDER BY budgetId, periodStart") androidx.lifecycle.LiveData<List<BudgetPeriod>> observePeriods();
    @Query("SELECT * FROM budget_period_categories ORDER BY periodId, categoryId") androidx.lifecycle.LiveData<List<BudgetPeriodCategory>> observePeriodCategories();
    @Query("SELECT * FROM budget_periods ORDER BY budgetId, periodStart") List<BudgetPeriod> getPeriods();
    @Query("SELECT * FROM budget_period_categories ORDER BY periodId, categoryId") List<BudgetPeriodCategory> getPeriodCategories();
    @Query("SELECT * FROM budget_periods WHERE budgetId = :budgetId AND periodStart = :start") BudgetPeriod getPeriod(long budgetId, String start);
    @Query("SELECT * FROM budget_period_categories WHERE periodId = :periodId") List<BudgetPeriodCategory> getPeriodCategories(long periodId);
    @Insert(onConflict = OnConflictStrategy.ABORT) long insertPeriod(BudgetPeriod value);
    @Update void updatePeriod(BudgetPeriod value);
    @Delete void deletePeriod(BudgetPeriod value);
    @Insert(onConflict = OnConflictStrategy.ABORT) void insertPeriodCategories(List<BudgetPeriodCategory> values);
    @Query("DELETE FROM budget_period_categories WHERE periodId = :periodId") void deletePeriodCategories(long periodId);
    @Query("DELETE FROM debt_installments WHERE debtId = :debtId") void deleteInstallments(long debtId);
    @Query("SELECT * FROM debt_payments WHERE debtId = :debtId ORDER BY date, id") List<DebtPayment> getDebtPayments(long debtId);

    // ---- v9: reservations, wishlist, annual plans ----
    @Query("SELECT * FROM reservations ORDER BY date DESC, id DESC") LiveData<List<Reservation>> observeReservations();
    @Query("SELECT * FROM reservations ORDER BY date DESC, id DESC") List<Reservation> getReservations();
    @Query("SELECT * FROM reservations WHERE id = :id") Reservation getReservation(long id);
    @Query("SELECT COALESCE(SUM(amountMinor), 0) FROM reservations WHERE accountId = :accountId AND status = 'ACTIVE'") long reservedIn(long accountId);
    @Query("SELECT COALESCE(SUM(amountMinor), 0) FROM reservations WHERE goalId = :goalId AND status = 'ACTIVE'") long reservedForGoal(long goalId);
    @Query("SELECT COALESCE(SUM(amountMinor), 0) FROM reservations WHERE goalId = :goalId AND accountId = :accountId AND status = 'ACTIVE'") long reservedForGoalIn(long goalId, long accountId);
    @Query("SELECT accountId FROM reservations WHERE goalId = :goalId AND status = 'ACTIVE' GROUP BY accountId HAVING SUM(amountMinor) > 0 ORDER BY SUM(amountMinor) DESC LIMIT 1") Long largestGoalWallet(long goalId);
    @Query("SELECT * FROM reservations WHERE clientReference = :reference LIMIT 1") Reservation getReservationByReference(String reference);
    @Insert long insertReservation(Reservation value);
    @Update void updateReservation(Reservation value);

    @Query("SELECT * FROM wishlist_items ORDER BY position, id") LiveData<List<WishlistItem>> observeWishlist();
    @Query("SELECT * FROM wishlist_items ORDER BY position, id") List<WishlistItem> getWishlist();
    @Query("SELECT * FROM wishlist_items WHERE id = :id") WishlistItem getWishlistItem(long id);
    @Insert long insertWishlistItem(WishlistItem value);
    @Update void updateWishlistItem(WishlistItem value);

    @Query("SELECT * FROM annual_plans ORDER BY year DESC") LiveData<List<AnnualPlan>> observeAnnualPlans();
    @Query("SELECT * FROM annual_plans ORDER BY year DESC") List<AnnualPlan> getAnnualPlans();
    @Query("SELECT * FROM annual_plans WHERE year = :year LIMIT 1") AnnualPlan getAnnualPlan(int year);
    @Insert long insertAnnualPlan(AnnualPlan value);
    @Update void updateAnnualPlan(AnnualPlan value);
}
