package com.example.financebuddy.data;

import com.example.financebuddy.data.entity.*;
import com.example.financebuddy.domain.BudgetPeriods;
import org.json.JSONArray;
import org.json.JSONObject;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.*;

/** Portable versioned local backup. No filesystem or network access occurs here. */
final class FinanceBackup {
    private FinanceBackup() {}
    /** Format written by this version. Bump it in the same release as any schema (column) change. */
    static final int CURRENT_FORMAT = 10;
    /** Restore reads the whole file into memory, so export refuses anything restore could not read back. */
    static final int MAX_BACKUP_CHARS = 20 * 1024 * 1024;
    /**
     * "Class.field" → first backup format containing that field. A backup older than a field may omit it;
     * the field then keeps the entity's default value. Fields absent from this map exist since format 1,
     * so a backup missing them is corrupt and is rejected.
     * Example for schema v4: FIELD_INTRODUCED_IN.put("LedgerTransaction.categoryNameSnapshot", 4);
     */
    static final Map<String, Integer> FIELD_INTRODUCED_IN = new HashMap<>();
    static {
        FIELD_INTRODUCED_IN.put("RecurringTransaction.anchorDate", 4); // schema v4: recurrence anchors
        FIELD_INTRODUCED_IN.put("FinancialReminder.anchorDate", 4);
        // schema v5: wallets, income sources, void, category snapshots, scenario item keys
        for (String field : new String[]{"LedgerTransaction.accountId", "LedgerTransaction.categoryNameSnapshot", "LedgerTransaction.voidedAt",
                "LedgerTransaction.voidReason", "Income.accountId", "Income.incomeSourceId", "Income.status", "Income.voidedAt", "Income.voidReason",
                "DebtPayment.accountId", "SavingsContribution.accountId", "RecurringTransaction.accountId", "ScenarioItem.itemKey", "ScenarioItem.byMonthDay"})
            FIELD_INTRODUCED_IN.put(field, 5);
        // schema v6: plan kinds and buffer, budget source link, repayment split
        for (String field : new String[]{"ScenarioPlan.kind", "ScenarioPlan.baseScenarioId", "ScenarioPlan.bufferMinor", "Budget.sourceScenarioId",
                "Budget.sourceRevisionId", "Budget.sourceCase", "DebtPayment.principalMinor", "DebtPayment.interestMinor"})
            FIELD_INTRODUCED_IN.put(field, 6);
        FIELD_INTRODUCED_IN.put("Budget.repeats", 7);   // schema v7: rolling budget periods
        FIELD_INTRODUCED_IN.put("LedgerTransaction.importKey", 8);   // schema v8: statement import
        FIELD_INTRODUCED_IN.put("Income.importKey", 8);
        // schema v9: refocus (goal, debt and routine fields)
        for (String field : new String[]{"SavingsGoal.description", "SavingsGoal.notes", "SavingsGoal.position", "SavingsGoal.planId",
                "SavingsGoal.fundAccountId", "Debt.description", "Debt.borrowedDate", "Debt.position", "Debt.completedAt",
                "ScenarioPlan.planType", "ScenarioPlan.days", "ScenarioItem.accountId", "ActualExpenseRecord.accountId"})
            FIELD_INTRODUCED_IN.put(field, 9);
        // schema v10: the app-wide category list
        for (String field : new String[]{"BudgetCategory.globalCategoryId", "LedgerTransaction.globalCategoryId", "RecurringTransaction.globalCategoryId"})
            FIELD_INTRODUCED_IN.put(field, 10);
    }

    static String exportData(FinanceDatabase database) {
        final String[] output = new String[1];
        database.runInTransaction(() -> {
            try {
                FinanceDao dao = database.dao();
                JSONObject root = new JSONObject();
                root.put("formatVersion", CURRENT_FORMAT);
                root.put("exportedAt", System.currentTimeMillis());
                root.put("Users", encode(dao.getUsers()));
                root.put("Budgets", encode(dao.getBudgets()));
                root.put("Categories", encode(dao.getCategories()));
                root.put("GlobalCategories", encode(dao.getGlobalCategories()));
                root.put("Income", encode(dao.getAllIncome()));
                root.put("Debts", encode(dao.getDebts()));
                root.put("Goals", encode(dao.getGoals()));
                root.put("Transactions", encode(dao.getAllTransactions()));
                root.put("DebtPayments", encode(dao.getDebtPayments()));
                root.put("Contributions", encode(dao.getContributions()));
                root.put("RecurringTransactions", encode(dao.getRecurringTransactions()));
                root.put("Reminders", encode(dao.getReminders()));
                root.put("ScenarioPlans", encode(database.scenarioDao().plans()));
                root.put("ScenarioItems", encode(database.scenarioDao().items()));
                root.put("ScenarioRevisions", encode(database.scenarioDao().revisions()));
                root.put("ScenarioActuals", encode(database.scenarioDao().actuals()));
                root.put("DailySessions", encode(database.dailyScenarioDao().sessions()));
                root.put("DailyItems", encode(database.dailyScenarioDao().items()));
                root.put("DailyRecords", encode(database.dailyScenarioDao().records()));
                root.put("DailyHistory", encode(database.dailyScenarioDao().history()));
                root.put("Accounts", encode(dao.getAccounts()));
                root.put("Transfers", encode(dao.getTransfers()));
                root.put("FeeBands", encode(dao.getFeeBands()));
                root.put("IncomeSources", encode(dao.getIncomeSources()));
                root.put("AuditLog", encode(dao.getAuditLog()));
                root.put("ScenarioIncomes", encode(database.scenarioDao().incomes()));
                root.put("ScenarioDeltas", encode(database.scenarioDao().deltas()));
                root.put("DebtTerms", encode(dao.getDebtTerms()));
                root.put("DebtInstallments", encode(dao.getInstallments()));
                root.put("BudgetPeriods", encode(dao.getPeriods()));
                root.put("BudgetPeriodCategories", encode(dao.getPeriodCategories()));
                root.put("AnnualPlans", encode(dao.getAnnualPlans()));
                root.put("WishlistItems", encode(dao.getWishlist()));
                root.put("Reservations", encode(dao.getReservations()));
                output[0] = root.toString(); // compact: indentation added ~30 % to the file size
            } catch (Exception error) { throw new IllegalArgumentException("Unable to create backup", error); }
        });
        if (output[0].length() > MAX_BACKUP_CHARS)
            throw new IllegalStateException("Backup not saved: your records exceed the 20 MB size that restore can read. Delete the empty file that was created.");
        return output[0];
    }

    static void restoreData(FinanceDatabase database, String json) {
        if (json == null || json.length() > MAX_BACKUP_CHARS)
            throw new IllegalArgumentException("Backup is missing or larger than 20 MB");
        try {
            JSONObject root = new JSONObject(json);
            int version = root.getInt("formatVersion");
            if (version < 1 || version > CURRENT_FORMAT)
                throw new IllegalArgumentException("Unsupported backup version");
            List<User> users = decode(root.getJSONArray("Users"), User.class, version);
            List<Budget> budgets = decode(root.getJSONArray("Budgets"), Budget.class, version);
            List<BudgetCategory> categories = decode(root.getJSONArray("Categories"), BudgetCategory.class, version);
            List<Income> income = decode(root.getJSONArray("Income"), Income.class, version);
            List<Debt> debts = decode(root.getJSONArray("Debts"), Debt.class, version);
            List<SavingsGoal> goals = decode(root.getJSONArray("Goals"), SavingsGoal.class, version);
            List<LedgerTransaction> transactions = decode(root.getJSONArray("Transactions"), LedgerTransaction.class, version);
            List<DebtPayment> debtpayments = decode(root.getJSONArray("DebtPayments"), DebtPayment.class, version);
            List<SavingsContribution> contributions = decode(root.getJSONArray("Contributions"), SavingsContribution.class, version);
            List<RecurringTransaction> recurringtransactions = decode(root.getJSONArray("RecurringTransactions"), RecurringTransaction.class, version);
            List<FinancialReminder> reminders = decode(root.getJSONArray("Reminders"), FinancialReminder.class, version);
            List<ScenarioPlan> scenarioPlans = decode(version == 1 ? new JSONArray() : root.getJSONArray("ScenarioPlans"), ScenarioPlan.class, version);
            List<ScenarioItem> scenarioItems = decode(version == 1 ? new JSONArray() : root.getJSONArray("ScenarioItems"), ScenarioItem.class, version);
            List<ScenarioRevision> scenarioRevisions = decode(version == 1 ? new JSONArray() : root.getJSONArray("ScenarioRevisions"), ScenarioRevision.class, version);
            List<ScenarioActual> scenarioActuals = decode(version == 1 ? new JSONArray() : root.getJSONArray("ScenarioActuals"), ScenarioActual.class, version);
            List<DailyScenarioSession> dailySessions = decode(version < 3 ? new JSONArray() : root.getJSONArray("DailySessions"), DailyScenarioSession.class, version);
            List<DailyScenarioItem> dailyItems = decode(version < 3 ? new JSONArray() : root.getJSONArray("DailyItems"), DailyScenarioItem.class, version);
            List<ActualExpenseRecord> dailyRecords = decode(version < 3 ? new JSONArray() : root.getJSONArray("DailyRecords"), ActualExpenseRecord.class, version);
            List<ExpenseAdjustmentHistory> dailyHistory = decode(version < 3 ? new JSONArray() : root.getJSONArray("DailyHistory"), ExpenseAdjustmentHistory.class, version);
            List<Account> accounts = decode(version < 5 ? new JSONArray() : root.getJSONArray("Accounts"), Account.class, version);
            List<Transfer> transfers = decode(version < 5 ? new JSONArray() : root.getJSONArray("Transfers"), Transfer.class, version);
            List<MobileMoneyFeeBand> feeBands = decode(version < 5 ? new JSONArray() : root.getJSONArray("FeeBands"), MobileMoneyFeeBand.class, version);
            List<IncomeSource> incomeSources = decode(version < 5 ? new JSONArray() : root.getJSONArray("IncomeSources"), IncomeSource.class, version);
            List<AuditEntry> auditLog = decode(version < 5 ? new JSONArray() : root.getJSONArray("AuditLog"), AuditEntry.class, version);
            List<ScenarioIncome> scenarioIncomes = decode(version < 6 ? new JSONArray() : root.getJSONArray("ScenarioIncomes"), ScenarioIncome.class, version);
            List<ScenarioDelta> scenarioDeltas = decode(version < 6 ? new JSONArray() : root.getJSONArray("ScenarioDeltas"), ScenarioDelta.class, version);
            List<DebtTerms> debtTerms = decode(version < 6 ? new JSONArray() : root.getJSONArray("DebtTerms"), DebtTerms.class, version);
            List<DebtInstallment> installments = decode(version < 6 ? new JSONArray() : root.getJSONArray("DebtInstallments"), DebtInstallment.class, version);
            List<BudgetPeriod> periods = decode(version < 7 ? new JSONArray() : root.getJSONArray("BudgetPeriods"), BudgetPeriod.class, version);
            List<BudgetPeriodCategory> periodCategories = decode(version < 7 ? new JSONArray() : root.getJSONArray("BudgetPeriodCategories"), BudgetPeriodCategory.class, version);
            List<AnnualPlan> annualPlans = decode(version < 9 ? new JSONArray() : root.getJSONArray("AnnualPlans"), AnnualPlan.class, version);
            List<WishlistItem> wishlist = decode(version < 9 ? new JSONArray() : root.getJSONArray("WishlistItems"), WishlistItem.class, version);
            List<Reservation> reservations = decode(version < 9 ? new JSONArray() : root.getJSONArray("Reservations"), Reservation.class, version);
            List<Category> globalCategories = decode(version < 10 ? new JSONArray() : root.getJSONArray("GlobalCategories"), Category.class, version);
            Set<Long> globalIds = new HashSet<>(); Set<String> globalKeys = new HashSet<>();
            for (Category c : globalCategories) {
                if (c.nameKey.isEmpty() || !c.nameKey.equals(Categories.key(c.name)) || !globalKeys.add(c.nameKey)) throw new IllegalArgumentException("Invalid or duplicate category");
                requireChoice(c.status, Category.ACTIVE, Category.ARCHIVED);
                globalIds.add(c.id);
            }
            for (BudgetCategory c : categories) requireCategory(c.globalCategoryId, globalIds);
            for (LedgerTransaction t : transactions) requireCategory(t.globalCategoryId, globalIds);
            for (RecurringTransaction r : recurringtransactions) requireCategory(r.globalCategoryId, globalIds);
            Map<Long, Account> accountMap = new HashMap<>();
            Set<String> accountNames = new HashSet<>();
            for (Account account : accounts) {
                if (account.name.trim().isEmpty() || !accountNames.add(account.name + "|" + account.currency)) throw new IllegalArgumentException("Invalid or duplicate wallet");
                requireChoice(account.type, Account.CASH, Account.MOBILE_MONEY, Account.BANK, Account.SACCO, Account.OTHER, Account.SAVINGS);
                requireChoice(account.status, "ACTIVE", "ARCHIVED");
                accountMap.put(account.id, account);
            }
            Map<Long, IncomeSource> sourceMap = new HashMap<>();
            for (IncomeSource source : incomeSources) {
                if (source.name.trim().isEmpty() || source.expectedMinMinor < 0 || source.expectedTypicalMinor < 0 || source.expectedMaxMinor < 0)
                    throw new IllegalArgumentException("Invalid income source");
                validateAccount(source.accountId, source.currency, accountMap);
                sourceMap.put(source.id, source);
            }
            for (MobileMoneyFeeBand band : feeBands)
                if (band.minAmountMinor < 0 || band.maxAmountMinor < band.minAmountMinor || band.feeMinor < 0) throw new IllegalArgumentException("Invalid mobile money fee band");
            Map<Long, ScenarioPlan> scenarioMap = new HashMap<>();
            for (ScenarioPlan plan : scenarioPlans) { ScenarioRepository.validatePlan(plan); scenarioMap.put(plan.id, plan); }
            for (ScenarioPlan plan : scenarioPlans) {
                requireChoice(plan.kind, ScenarioPlan.STANDALONE, ScenarioPlan.BASE, ScenarioPlan.VARIANT);
                ScenarioPlan base = plan.baseScenarioId == null ? null : scenarioMap.get(plan.baseScenarioId);
                if (ScenarioPlan.VARIANT.equals(plan.kind) != (plan.baseScenarioId != null)
                        || (plan.baseScenarioId != null && (base == null || !ScenarioPlan.BASE.equals(base.kind) || !base.currency.equals(plan.currency))))
                    throw new IllegalArgumentException("Variant plan does not match its base");
            }
            Set<String> incomeKeys = new HashSet<>();
            for (ScenarioIncome line : scenarioIncomes) {
                ScenarioRepository.validateIncome(line);
                if (!scenarioMap.containsKey(line.scenarioId) || !incomeKeys.add(line.incomeKey)) throw new IllegalArgumentException("Plan income has no parent or a duplicate key");
                if (line.incomeSourceId != null && !sourceMap.containsKey(line.incomeSourceId)) throw new IllegalArgumentException("Plan income source is missing");
            }
            Set<String> deltaPositions = new HashSet<>();
            for (ScenarioDelta delta : scenarioDeltas) {
                ScenarioPlan owner = scenarioMap.get(delta.scenarioId);
                if (owner == null || !ScenarioPlan.VARIANT.equals(owner.kind) || delta.type.isEmpty() || !deltaPositions.add(delta.scenarioId + "|" + delta.position))
                    throw new IllegalArgumentException("Invalid what-if change");
                new JSONObject(delta.payloadJson);
            }
            Map<Long, ScenarioItem> itemMap = new HashMap<>();
            for (ScenarioItem item : scenarioItems) {
                ScenarioRepository.validateItem(item);
                if (!scenarioMap.containsKey(item.scenarioId)) throw new IllegalArgumentException("Scenario item has no parent");
                itemMap.put(item.id, item);
            }
            for (ScenarioRevision revision : scenarioRevisions) {
                if (!scenarioMap.containsKey(revision.scenarioId)) throw new IllegalArgumentException("Scenario history has no parent");
                JSONObject snapshot = new JSONObject(revision.snapshot);
                snapshot.getJSONObject("plan"); snapshot.getJSONArray("items");
            }
            Map<Long, LedgerTransaction> ledgerMap = new HashMap<>();
            for (LedgerTransaction transaction : transactions) ledgerMap.put(transaction.id, transaction);
            Set<Long> linkedTransactions = new HashSet<>();
            for (ScenarioActual actual : scenarioActuals) {
                ScenarioItem item = itemMap.get(actual.itemId);
                LedgerTransaction transaction = ledgerMap.get(actual.transactionId);
                if (item == null || transaction == null || !linkedTransactions.add(actual.transactionId)
                        || !scenarioMap.get(item.scenarioId).currency.equals(transaction.currency))
                    throw new IllegalArgumentException("Invalid scenario actual expense link");
                requireChoice(actual.estimateType, "BEST", "REALISTIC", "WORST");
            }
            Map<Long, DailyScenarioSession> sessionMap = new HashMap<>();
            Set<String> sessionDays = new HashSet<>();
            for (DailyScenarioSession session : dailySessions) {
                if (session.scenarioId != null && (!scenarioMap.containsKey(session.scenarioId)
                        || !session.currency.equals(scenarioMap.get(session.scenarioId).currency))) throw new IllegalArgumentException("Invalid daily scenario reference");
                if (session.scenarioId != null && !sessionDays.add(session.scenarioId + ":" + session.date)) throw new IllegalArgumentException("Duplicate daily scenario/date");
                requireChoice(session.status, "OPEN", "CLOSED"); requireChoice(session.estimateType, "BEST", "REALISTIC", "WORST");
                if (session.version < 0 || session.scenarioName.trim().isEmpty()) throw new IllegalArgumentException("Invalid daily session");
                JSONObject snapshot = new JSONObject(session.sourceSnapshot); snapshot.getJSONObject("plan"); snapshot.getJSONArray("items");
                sessionMap.put(session.id, session);
            }
            Map<Long, DailyScenarioItem> dailyItemMap = new HashMap<>();
            for (DailyScenarioItem item : dailyItems) {
                DailyScenarioSession session = sessionMap.get(item.sessionId);
                ScenarioItem source = item.sourceItemId == null ? null : itemMap.get(item.sourceItemId);
                if (session == null || (item.sourceItemId != null && (source == null || !Objects.equals(session.scenarioId, source.scenarioId)))) throw new IllegalArgumentException("Invalid daily item reference");
                if (item.version < 0 || item.position < 0 || item.name.trim().isEmpty() || item.category.trim().isEmpty()
                        || (item.unplanned && (item.plannedMinor != 0 || item.originalPlannedMinor != 0 || item.sourceItemId != null))) throw new IllegalArgumentException("Invalid daily item");
                dailyItemMap.put(item.id, item);
            }
            Set<Long> recordedDailyItems = new HashSet<>(), dailyPayments = new HashSet<>();
            for (ActualExpenseRecord record : dailyRecords) {
                DailyScenarioItem item = dailyItemMap.get(record.dailyItemId);
                if (item == null || !recordedDailyItems.add(item.id) || record.version < 0) throw new IllegalArgumentException("Invalid or duplicate daily outcome");
                com.example.financebuddy.domain.DailyReconciliation.validate(item.plannedMinor, record.actualMinor, record.status, record.customOutcome, record.explanation);
                if (record.alternativeTransport && !record.status.equals("FREE_OR_AVOIDED") && !record.status.equals("PAID_LESS")) throw new IllegalArgumentException("Invalid transport saving");
                if ((record.actualMinor > 0) != (record.transactionId != null) || (record.ownsTransaction && record.transactionId == null)) throw new IllegalArgumentException("Daily payment link does not match outcome");
                if (record.transactionId != null) {
                    LedgerTransaction transaction = ledgerMap.get(record.transactionId); DailyScenarioSession session = sessionMap.get(item.sessionId);
                    if (transaction == null || !dailyPayments.add(transaction.id) || transaction.amountMinor != record.actualMinor
                            || !transaction.currency.equals(session.currency) || !transaction.date.equals(session.date) || !transaction.status.equals("POSTED")) throw new IllegalArgumentException("Invalid daily payment link");
                    for (ScenarioActual legacy : scenarioActuals) if (legacy.transactionId == transaction.id && !Objects.equals(item.sourceItemId, legacy.itemId)) throw new IllegalArgumentException("Daily payment belongs to another scenario item");
                }
            }
            if (recordedDailyItems.size() != dailyItems.size()) throw new IllegalArgumentException("Daily item is missing its outcome");
            for (ExpenseAdjustmentHistory history : dailyHistory) {
                if (!sessionMap.containsKey(history.sessionId) || (history.dailyItemId != null && (!dailyItemMap.containsKey(history.dailyItemId)
                        || dailyItemMap.get(history.dailyItemId).sessionId != history.sessionId))) throw new IllegalArgumentException("Invalid daily audit reference");
                requireChoice(history.action, "START", "ADD_UNPLANNED", "EDIT_DAILY_PLAN", "OUTCOME", "CLOSE", "REOPEN");
                if (!history.beforeSnapshot.isEmpty()) new JSONObject(history.beforeSnapshot);
                new JSONObject(history.afterSnapshot);
            }
            Map<Long, Budget> budgetMap = new HashMap<>();
            for (Budget budget : budgets) {
                if (budget.name.trim().isEmpty()) throw new IllegalArgumentException("Budget name is required");
                FinanceRepository.validateDate(budget.startDate);
                FinanceRepository.validateDate(budget.endDate);
                if (budget.endDate.compareTo(budget.startDate) < 0) throw new IllegalArgumentException("Invalid budget period");
                requireChoice(budget.sourceCase, "", "BEST", "REALISTIC", "WORST");
                if (budget.sourceScenarioId != null && !scenarioMap.containsKey(budget.sourceScenarioId)) throw new IllegalArgumentException("Budget plan link is missing");
                if (budget.sourceRevisionId != null && scenarioRevisions.stream().noneMatch(r -> r.id == budget.sourceRevisionId)) throw new IllegalArgumentException("Budget plan version link is missing");
                budgetMap.put(budget.id, budget);
            }
            Map<Long, BudgetCategory> categoryMap = new HashMap<>();
            for (BudgetCategory category : categories) {
                categoryMap.put(category.id, category);
                if (category.allocationPercentBasisPoints < 0 || category.allocationPercentBasisPoints > 10000)
                    throw new IllegalArgumentException("Invalid category percentage");
            }
            Map<Long, BudgetPeriod> periodMap = new HashMap<>();
            Set<String> periodStarts = new HashSet<>();
            for (BudgetPeriod period : periods) {
                Budget budget = budgetMap.get(period.budgetId);
                if (budget == null || !budget.repeats || !periodStarts.add(period.budgetId + "|" + period.periodStart)) throw new IllegalArgumentException("Budget period has no repeating budget");
                requireChoice(period.status, BudgetPeriod.OPEN, BudgetPeriod.CLOSED);
                FinanceRepository.validateDate(period.periodStart); FinanceRepository.validateDate(period.periodEnd);
                BudgetPeriods.Period expected = BudgetPeriodPlans.periodAt(budget, java.time.LocalDate.parse(period.periodStart));
                if (expected == null || !expected.start.toString().equals(period.periodStart) || !expected.end.toString().equals(period.periodEnd)
                        || period.incomeMinor < 0 || period.savingsAllocationMinor < 0 || period.debtAllocationMinor < 0) throw new IllegalArgumentException("Invalid budget period");
                periodMap.put(period.id, period);
            }
            Set<String> periodCategoryKeys = new HashSet<>();
            for (BudgetPeriodCategory c : periodCategories) {
                BudgetPeriod period = periodMap.get(c.periodId); BudgetCategory category = categoryMap.get(c.categoryId);
                if (period == null || category == null || category.budgetId != period.budgetId || c.limitMinor < 0 || !periodCategoryKeys.add(c.periodId + "|" + c.categoryId))
                    throw new IllegalArgumentException("Invalid budget period limit");
            }
            Map<Long, Debt> debtMap = new HashMap<>();
            for (Debt debt : debts) {
                if (debt.outstandingMinor > debt.originalMinor || debt.interestRateBasisPoints < 0)
                    throw new IllegalArgumentException("Invalid debt balance or rate");
                debtMap.put(debt.id, debt);
            }
            Set<Long> termDebts = new HashSet<>();
            for (DebtTerms terms : debtTerms) {
                if (!debtMap.containsKey(terms.debtId) || !termDebts.add(terms.debtId)) throw new IllegalArgumentException("Loan terms have no debt");
                requireChoice(terms.method, DebtTerms.REDUCING, DebtTerms.FLAT, DebtTerms.FIXED_FEE);
                requireChoice(terms.frequency, "MONTHLY", "WEEKLY");
                if (terms.termCount <= 0 || terms.rateBasisPoints < 0 || terms.financeFeeMinor < 0 || terms.upfrontFeeMinor < 0) throw new IllegalArgumentException("Invalid loan terms");
                FinanceRepository.validateDate(terms.firstDueDate);
            }
            Set<String> installmentNumbers = new HashSet<>();
            for (DebtInstallment installment : installments) {
                if (!termDebts.contains(installment.debtId) || !installmentNumbers.add(installment.debtId + "|" + installment.number) || installment.number < 1
                        || installment.principalMinor < 0 || installment.interestMinor < 0 || installment.balanceAfterMinor < 0) throw new IllegalArgumentException("Invalid loan installment");
                FinanceRepository.validateDate(installment.dueDate);
            }
            if (version >= 6) for (DebtPayment payment : debtpayments)
                if (payment.principalMinor < 0 || payment.interestMinor < 0 || Math.addExact(payment.principalMinor, payment.interestMinor) != payment.amountMinor)
                    throw new IllegalArgumentException("Repayment principal and interest do not add up");
            Map<Long, SavingsGoal> goalMap = new HashMap<>();
            for (SavingsGoal goal : goals) {
                if (goal.targetMinor <= 0) throw new IllegalArgumentException("Savings target must be positive");
                goalMap.put(goal.id, goal);
            }
            for (LedgerTransaction item : transactions) {
                validateBudgetCurrency(item.budgetId, item.currency, budgetMap);
                if (item.categoryId != null) {
                    BudgetCategory category = categoryMap.get(item.categoryId);
                    if (category == null || item.budgetId == null || category.budgetId != item.budgetId)
                        throw new IllegalArgumentException("Expense category belongs to another budget");
                }
            }
            for (LedgerTransaction item : transactions) {
                validateAccount(item.accountId, item.currency, accountMap);
                requireChoice(item.status, "POSTED", "VOID");
            }
            for (Income item : income) {
                validateBudgetCurrency(item.budgetId, item.currency, budgetMap);
                validateAccount(item.accountId, item.currency, accountMap);
                requireChoice(item.status, "POSTED", "VOID");
                if (item.incomeSourceId != null && (!sourceMap.containsKey(item.incomeSourceId) || !sourceMap.get(item.incomeSourceId).currency.equals(item.currency)))
                    throw new IllegalArgumentException("Income source does not match income");
            }
            Set<Long> feeRows = new HashSet<>();
            for (Transfer item : transfers) {
                Account from = accountMap.get(item.fromAccountId), to = accountMap.get(item.toAccountId);
                if (from == null || to == null || item.fromAccountId == item.toAccountId || !from.currency.equals(item.currency)
                        || !to.currency.equals(item.currency) || item.amountMinor <= 0 || item.feeMinor < 0) throw new IllegalArgumentException("Invalid transfer");
                requireChoice(item.status, "POSTED", "VOID");
                FinanceRepository.validateDate(item.date);
                if ((item.feeMinor > 0) != (item.feeTransactionId != null)) throw new IllegalArgumentException("Transfer fee link does not match its fee");
                if (item.feeTransactionId != null) {
                    LedgerTransaction fee = ledgerMap.get(item.feeTransactionId);
                    if (fee == null || !feeRows.add(fee.id) || fee.amountMinor != item.feeMinor || !fee.currency.equals(item.currency)
                            || !Objects.equals(fee.accountId, item.fromAccountId)) throw new IllegalArgumentException("Invalid transfer fee");
                }
            }
            for (Debt item : debts) validateBudgetCurrency(item.budgetId, item.currency, budgetMap);
            for (SavingsGoal item : goals) validateBudgetCurrency(item.budgetId, item.currency, budgetMap);
            for (DebtPayment item : debtpayments) {
                validateAccount(item.accountId, item.currency, accountMap);
                Debt parent = debtMap.get(item.debtId);
                if (parent == null || !parent.currency.equals(item.currency))
                    throw new IllegalArgumentException("Debt payment currency does not match debt");
                validateBudgetCurrency(item.budgetId, item.currency, budgetMap);
            }
            for (SavingsContribution item : contributions) {
                validateAccount(item.accountId, item.currency, accountMap);
                SavingsGoal parent = goalMap.get(item.goalId);
                if (parent == null || !parent.currency.equals(item.currency))
                    throw new IllegalArgumentException("Savings currency does not match goal");
                validateBudgetCurrency(item.budgetId, item.currency, budgetMap);
            }
            for (RecurringTransaction item : recurringtransactions) {
                validateAccount(item.accountId, item.currency, accountMap);
                if (item.name.trim().isEmpty() || item.amountMinor <= 0)
                    throw new IllegalArgumentException("Recurring transactions require a name and positive amount");
                requireChoice(item.type, "INCOME", "EXPENSE");
                requireChoice(item.frequency, "DAILY", "WEEKLY", "MONTHLY", "YEARLY");
                requireChoice(item.status, "ACTIVE", "COMPLETED", "ARCHIVED", FinanceRepository.NEEDS_ATTENTION, FinanceRepository.CATCH_UP);
                FinanceRepository.validateDate(item.nextDate);
                validateBudgetCurrency(item.budgetId, item.currency, budgetMap);
                if ("INCOME".equals(item.type) && item.categoryId != null)
                    throw new IllegalArgumentException("Recurring income cannot have an expense category");
                if (item.categoryId != null) {
                    BudgetCategory category = categoryMap.get(item.categoryId);
                    if (category == null || item.budgetId == null || category.budgetId != item.budgetId)
                        throw new IllegalArgumentException("Recurring category belongs to another budget");
                }
            }
            for (FinancialReminder item : reminders) {
                if (item.title.trim().isEmpty()) throw new IllegalArgumentException("Reminder title is required");
                FinanceRepository.validateDate(item.dueDate);
                requireChoice(item.type, "BILL", "SPENDING_SUMMARY", "BUDGET_REVIEW", "SAVINGS");
                requireChoice(item.frequency, "ONCE", "DAILY", "WEEKLY", "MONTHLY");
                requireChoice(item.status, "ACTIVE", "COMPLETED", "ARCHIVED");
                if (item.budgetId != null && !budgetMap.containsKey(item.budgetId))
                    throw new IllegalArgumentException("Reminder budget is missing");
                if (item.debtId != null) {
                    Debt debt = debtMap.get(item.debtId);
                    if (debt == null || (item.budgetId != null && debt.budgetId != null && !item.budgetId.equals(debt.budgetId)))
                        throw new IllegalArgumentException("Reminder debt does not match its budget");
                }
                if (item.goalId != null) {
                    SavingsGoal goal = goalMap.get(item.goalId);
                    if (goal == null || (item.budgetId != null && goal.budgetId != null && !item.budgetId.equals(goal.budgetId)))
                        throw new IllegalArgumentException("Reminder goal does not match its budget");
                }
            }
            validateV9(annualPlans, wishlist, reservations, goals, debts, accountMap, income, transactions, debtpayments, scenarioPlans, scenarioItems, dailyRecords);
            database.runInTransaction(() -> {
                FinanceDao dao = database.dao();
                androidx.sqlite.db.SupportSQLiteDatabase sql = database.getOpenHelper().getWritableDatabase();
                for (String table : new String[]{"reservations", "wishlist_items", "annual_plans"}) sql.execSQL("DELETE FROM " + table);
                for (String table : new String[]{"audit_log", "transfers", "mobile_money_fee_bands", "budget_period_categories", "budget_periods"}) sql.execSQL("DELETE FROM " + table);
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM expense_adjustment_history");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM actual_expense_records");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM daily_scenario_items");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM daily_scenario_sessions");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM scenario_actuals");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM scenario_revisions");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM scenario_items");
                sql.execSQL("DELETE FROM scenario_plans WHERE baseScenarioId IS NOT NULL"); // variants before their base (RESTRICT)
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM scenario_plans");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM financial_reminders");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM recurring_transactions");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM savings_contributions");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM debt_payments");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM ledger_transactions");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM savings_goals");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM debts");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM income");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM budget_categories");
                sql.execSQL("DELETE FROM categories");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM budgets");
                database.getOpenHelper().getWritableDatabase().execSQL("DELETE FROM users");
                sql.execSQL("DELETE FROM income_sources");
                sql.execSQL("DELETE FROM accounts");
                for (Account item : accounts) dao.insertAccount(item);
                for (IncomeSource item : incomeSources) dao.insertIncomeSource(item);
                for (MobileMoneyFeeBand item : feeBands) dao.insertFeeBand(item);
                for (User item : users) dao.insertUser(item);
                // Plans and their versions before budgets (budgets link to them); a base before its variants.
                List<ScenarioPlan> plansInOrder = new ArrayList<>(scenarioPlans);
                plansInOrder.sort((a, b) -> Boolean.compare(a.baseScenarioId != null, b.baseScenarioId != null));
                for (ScenarioPlan item : plansInOrder) database.scenarioDao().insertPlan(item);
                for (ScenarioRevision item : scenarioRevisions) database.scenarioDao().insertRevision(item);
                for (ScenarioIncome item : scenarioIncomes) database.scenarioDao().insertIncome(item);
                for (ScenarioDelta item : scenarioDeltas) database.scenarioDao().insertDelta(item);
                for (Budget item : budgets) dao.insertBudget(item);
                for (Category item : globalCategories) dao.insertGlobalCategory(item);
                for (BudgetCategory item : categories) dao.insertCategory(item);
                for (BudgetPeriod item : periods) dao.insertPeriod(item);
                dao.insertPeriodCategories(periodCategories);
                for (Income item : income) dao.insertIncome(item);
                for (Debt item : debts) dao.insertDebt(item);
                for (DebtTerms item : debtTerms) dao.insertDebtTerms(item);
                dao.insertInstallments(installments);
                for (SavingsGoal item : goals) dao.insertGoal(item);
                for (LedgerTransaction item : transactions) dao.insertTransaction(item);
                for (DebtPayment item : debtpayments) dao.insertDebtPayment(item);
                for (SavingsContribution item : contributions) dao.insertContribution(item);
                for (RecurringTransaction item : recurringtransactions) dao.insertRecurringTransaction(item);
                for (FinancialReminder item : reminders) dao.insertReminder(item);
                for (ScenarioItem item : scenarioItems) database.scenarioDao().insertItem(item);
                for (ScenarioActual item : scenarioActuals) database.scenarioDao().insertActual(item);
                for (DailyScenarioSession item : dailySessions) database.dailyScenarioDao().insertSession(item);
                for (DailyScenarioItem item : dailyItems) database.dailyScenarioDao().insertItem(item);
                for (ActualExpenseRecord item : dailyRecords) database.dailyScenarioDao().insertRecord(item);
                for (ExpenseAdjustmentHistory item : dailyHistory) database.dailyScenarioDao().insertHistory(item);
                for (Transfer item : transfers) dao.insertTransfer(item);
                for (AuditEntry item : auditLog) dao.insertAudit(item);
                for (AnnualPlan item : annualPlans) dao.insertAnnualPlan(item);
                for (WishlistItem item : wishlist) dao.insertWishlistItem(item);
                for (Reservation item : reservations) dao.insertReservation(item);
                // Older backups get wallets, snapshots, sources and item keys exactly as the v5 migration gives them.
                SchemaV5.backfill(sql);
                SchemaV6.backfill(sql);   // ... and income lines and repayment splits as the v6 migration gives them
                if (version < 9) SchemaV9.backfill(sql);   // ... and goal money moved into reservations as the v9 migration does
                if (version < 10) SchemaV10.backfill(sql);   // ... and the category list built from the budgets' own names
                SchemaV5.assertForeignKeys(sql);
            });
        } catch (RuntimeException error) { throw error; }
        catch (Exception error) { throw new IllegalArgumentException("Backup is invalid; existing records were preserved", error); }
    }

    private static void requireCategory(Long id, Set<Long> known) {
        if (id != null && !known.contains(id)) throw new IllegalArgumentException("Category is missing");
    }

    /** v9 records and links: every reference exists and currencies match. */
    private static void validateV9(List<AnnualPlan> plans, List<WishlistItem> wishlist, List<Reservation> reservations, List<SavingsGoal> goals,
                                   List<Debt> debts, Map<Long, Account> accounts, List<Income> income, List<LedgerTransaction> transactions,
                                   List<DebtPayment> payments, List<ScenarioPlan> scenarioPlans, List<ScenarioItem> scenarioItems,
                                   List<ActualExpenseRecord> dailyRecords) {
        Set<Long> planIds = new HashSet<>(), incomeIds = new HashSet<>(), transactionIds = new HashSet<>(), paymentIds = new HashSet<>();
        Set<Integer> years = new HashSet<>();
        for (AnnualPlan p : plans) {
            if (p.year < 1900 || p.year > 3000 || !years.add(p.year)) throw new IllegalArgumentException("Invalid or duplicate annual plan");
            requireChoice(p.status, AnnualPlan.ACTIVE, AnnualPlan.ARCHIVED);
            planIds.add(p.id);
        }
        for (Income i : income) incomeIds.add(i.id);
        for (LedgerTransaction t : transactions) transactionIds.add(t.id);
        for (DebtPayment p : payments) paymentIds.add(p.id);
        Map<Long, SavingsGoal> goalMap = new HashMap<>();
        for (SavingsGoal g : goals) {
            goalMap.put(g.id, g);
            requireChoice(g.status, "NOT_STARTED", "ACTIVE", "PAUSED", "COMPLETED");
            if (g.planId != null && !planIds.contains(g.planId)) throw new IllegalArgumentException("Goal plan is missing");
            if (g.fundAccountId != null && (!accounts.containsKey(g.fundAccountId) || !accounts.get(g.fundAccountId).currency.equals(g.currency)))
                throw new IllegalArgumentException("Goal savings fund is missing or in another currency");
        }
        Map<Long, Debt> debtMap = new HashMap<>();
        for (Debt d : debts) {
            debtMap.put(d.id, d);
            requireChoice(d.status, "ACTIVE", "COMPLETED");
            if (!d.borrowedDate.isEmpty()) FinanceRepository.validateDate(d.borrowedDate);
        }
        for (WishlistItem w : wishlist) {
            if (w.name.trim().isEmpty()) throw new IllegalArgumentException("Wishlist item needs a name");
            requireChoice(w.status, WishlistItem.WANTED, WishlistItem.SAVING, WishlistItem.PURCHASED, WishlistItem.DROPPED);
            if (w.planId != null && !planIds.contains(w.planId)) throw new IllegalArgumentException("Wishlist plan is missing");
            if (w.goalId != null && !goalMap.containsKey(w.goalId)) throw new IllegalArgumentException("Wishlist goal is missing");
            if (w.transactionId != null && !transactionIds.contains(w.transactionId)) throw new IllegalArgumentException("Wishlist purchase is missing");
            if (!w.addedDate.isEmpty()) FinanceRepository.validateDate(w.addedDate);
        }
        for (Reservation r : reservations) {
            Account a = accounts.get(r.accountId);
            if (a == null || !a.currency.equals(r.currency) || r.amountMinor == 0) throw new IllegalArgumentException("Invalid reservation");
            requireChoice(r.purpose, Reservation.GOAL, Reservation.DEBT, Reservation.BILL, Reservation.OTHER);
            requireChoice(r.status, Reservation.ACTIVE, Reservation.VOID);
            FinanceRepository.validateDate(r.date);
            if (r.goalId != null && (!goalMap.containsKey(r.goalId) || !goalMap.get(r.goalId).currency.equals(r.currency))) throw new IllegalArgumentException("Reservation goal is missing");
            if (Reservation.GOAL.equals(r.purpose) && r.goalId == null) throw new IllegalArgumentException("Goal reservation has no goal");
            if (r.debtId != null && !debtMap.containsKey(r.debtId)) throw new IllegalArgumentException("Reservation debt is missing");
            if (r.incomeId != null && !incomeIds.contains(r.incomeId)) throw new IllegalArgumentException("Reservation income is missing");
            if (r.spentTransactionId != null && !transactionIds.contains(r.spentTransactionId)) throw new IllegalArgumentException("Reservation expense is missing");
            if (r.spentPaymentId != null && !paymentIds.contains(r.spentPaymentId)) throw new IllegalArgumentException("Reservation payment is missing");
        }
        for (ScenarioPlan p : scenarioPlans) requireChoice(p.planType, ScenarioPlan.WHAT_IF, ScenarioPlan.ROUTINE);
        for (ScenarioItem i : scenarioItems) if (i.accountId != null && !accounts.containsKey(i.accountId)) throw new IllegalArgumentException("Routine wallet is missing");
        for (ActualExpenseRecord r : dailyRecords) if (r.accountId != null && !accounts.containsKey(r.accountId)) throw new IllegalArgumentException("Daily wallet is missing");
    }

    private static void validateBudgetCurrency(Long budgetId, String currency, Map<Long, Budget> budgets) {
        if (budgetId != null) {
            Budget budget = budgets.get(budgetId);
            if (budget == null || !budget.currency.equals(currency))
                throw new IllegalArgumentException("Record currency does not match budget");
        }
    }

    private static void validateAccount(Long accountId, String currency, Map<Long, Account> accounts) {
        if (accountId == null) return;
        Account account = accounts.get(accountId);
        if (account == null || !account.currency.equals(currency)) throw new IllegalArgumentException("Record wallet does not match its currency");
    }

    private static void requireChoice(String value, String... choices) {
        for (String choice : choices) if (choice.equals(value)) return;
        throw new IllegalArgumentException("Unsupported backup schedule value: " + value);
    }

    private static JSONArray encode(List<?> records) throws Exception {
        JSONArray result = new JSONArray();
        for (Object record : records) {
            JSONObject object = new JSONObject();
            for (Field field : record.getClass().getFields()) {
                if (!Modifier.isStatic(field.getModifiers())) {
                    Object value = field.get(record);
                    object.put(field.getName(), value == null ? JSONObject.NULL : value);
                }
            }
            result.put(object);
        }
        return result;
    }

    private static <T> List<T> decode(JSONArray rows, Class<T> type, int backupVersion) throws Exception {
        List<T> result = new ArrayList<>();
        Set<Long> identifiers = new HashSet<>();
        Set<String> references = new HashSet<>(), importKeys = new HashSet<>();
        for (int index = 0; index < rows.length(); index++) {
            JSONObject row = rows.getJSONObject(index);
            T record = type.getDeclaredConstructor().newInstance();
            for (Field field : type.getFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                String name = field.getName();
                if (!row.has(name)) {
                    Integer introducedIn = FIELD_INTRODUCED_IN.get(type.getSimpleName() + "." + name);
                    if (introducedIn != null && introducedIn > backupVersion) continue; // older backup: keep default
                    throw new IllegalArgumentException("Missing backup field: " + name);
                }
                Object value = row.get(name);
                if (value == JSONObject.NULL) {
                    if (field.getType() != Long.class && !name.equals("importKey")) throw new IllegalArgumentException("Unexpected null: " + name);
                    field.set(record, null);
                } else if (field.getType() == long.class || field.getType() == Long.class) {
                    long amount = Long.parseLong(value.toString());
                    if (name.endsWith("Minor") && amount < 0
                            && !((type == SavingsContribution.class || type == Reservation.class) && name.equals("amountMinor")))
                        throw new IllegalArgumentException("Negative financial amount");
                    field.set(record, amount);
                } else if (field.getType() == int.class) {
                    field.set(record, Integer.parseInt(value.toString()));
                } else if (field.getType() == boolean.class) {
                    if (!(value instanceof Boolean)) throw new IllegalArgumentException("Invalid boolean");
                    field.set(record, value);
                } else if (field.getType() == String.class) {
                    if (!(value instanceof String)) throw new IllegalArgumentException("Invalid text");
                    field.set(record, value);
                    if (name.equals("currency") || name.equals("defaultCurrency"))
                        FinanceRepository.validateCurrency((String) value);
                    if (name.equals("date")) FinanceRepository.validateDate((String) value);
                    if ((name.endsWith("Date") || name.equals("deadline")) && !((String) value).isEmpty())
                        FinanceRepository.validateDate((String) value);
                    if (name.equals("clientReference") && (((String) value).isEmpty() || !references.add((String) value)))
                        throw new IllegalArgumentException("Duplicate or missing financial event reference");
                    if (name.equals("importKey") && (((String) value).isEmpty() || !importKeys.add((String) value)))
                        throw new IllegalArgumentException("Duplicate or empty statement import key");
                } else throw new IllegalArgumentException("Unsupported backup field");
            }
            long id = type.getField("id").getLong(record);
            if (id <= 0 || !identifiers.add(id)) throw new IllegalArgumentException("Invalid or duplicate record ID");
            if ((type == Income.class || type == LedgerTransaction.class || type == DebtPayment.class)
                    && type.getField("amountMinor").getLong(record) <= 0)
                throw new IllegalArgumentException("Transaction amount must be positive");
            if (type == SavingsContribution.class && type.getField("amountMinor").getLong(record) == 0)
                throw new IllegalArgumentException("Contribution cannot be zero");
            result.add(record);
        }
        return result;
    }
}

