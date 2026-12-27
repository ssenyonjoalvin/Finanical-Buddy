package com.example.financebuddy.data;

import androidx.room.Database;
import androidx.room.RoomDatabase;
import com.example.financebuddy.data.entity.*;

/** Versioned local schema with explicit non-destructive migrations. */
@Database(entities = {User.class, Budget.class, BudgetCategory.class, Income.class, LedgerTransaction.class, Debt.class, DebtPayment.class, SavingsGoal.class, SavingsContribution.class, RecurringTransaction.class, FinancialReminder.class, ScenarioPlan.class, ScenarioItem.class, ScenarioRevision.class, ScenarioActual.class, DailyScenarioSession.class, DailyScenarioItem.class, ActualExpenseRecord.class, ExpenseAdjustmentHistory.class, Account.class, Transfer.class, MobileMoneyFeeBand.class, IncomeSource.class, AuditEntry.class, ScenarioIncome.class, ScenarioDelta.class, DebtTerms.class, DebtInstallment.class, BudgetPeriod.class, BudgetPeriodCategory.class, AnnualPlan.class, WishlistItem.class, Reservation.class, Category.class}, version = 10, exportSchema = true)
public abstract class FinanceDatabase extends RoomDatabase {
    public abstract FinanceDao dao();
    public abstract ScenarioDao scenarioDao();
    public abstract DailyScenarioDao dailyScenarioDao();
    public static final androidx.room.migration.Migration MIGRATION_2_3 = new androidx.room.migration.Migration(2, 3) {
        @Override public void migrate(androidx.sqlite.db.SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_scenario_sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, scenarioId INTEGER, sourceRevision INTEGER NOT NULL, scenarioName TEXT NOT NULL, currency TEXT NOT NULL, date TEXT NOT NULL, estimateType TEXT NOT NULL, sourceSnapshot TEXT NOT NULL, status TEXT NOT NULL, createdAt INTEGER NOT NULL, version INTEGER NOT NULL, FOREIGN KEY(scenarioId) REFERENCES scenario_plans(id) ON UPDATE NO ACTION ON DELETE SET NULL)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_daily_scenario_sessions_scenarioId_date ON daily_scenario_sessions(scenarioId,date)");
            db.execSQL("CREATE TABLE IF NOT EXISTS daily_scenario_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sessionId INTEGER NOT NULL, sourceItemId INTEGER, name TEXT NOT NULL, category TEXT NOT NULL, notes TEXT NOT NULL, sourceFrequency TEXT NOT NULL, originalPlannedMinor INTEGER NOT NULL, plannedMinor INTEGER NOT NULL, position INTEGER NOT NULL, unplanned INTEGER NOT NULL, version INTEGER NOT NULL, FOREIGN KEY(sessionId) REFERENCES daily_scenario_sessions(id) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(sourceItemId) REFERENCES scenario_items(id) ON UPDATE NO ACTION ON DELETE SET NULL)");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_daily_scenario_items_sessionId ON daily_scenario_items(sessionId)");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_daily_scenario_items_sourceItemId ON daily_scenario_items(sourceItemId)");
            db.execSQL("CREATE TABLE IF NOT EXISTS actual_expense_records (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, dailyItemId INTEGER NOT NULL, transactionId INTEGER, ownsTransaction INTEGER NOT NULL, status TEXT NOT NULL, actualMinor INTEGER NOT NULL, explanation TEXT NOT NULL, customOutcome TEXT NOT NULL, alternativeTransport INTEGER NOT NULL, version INTEGER NOT NULL, FOREIGN KEY(dailyItemId) REFERENCES daily_scenario_items(id) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(transactionId) REFERENCES ledger_transactions(id) ON UPDATE NO ACTION ON DELETE RESTRICT)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_actual_expense_records_dailyItemId ON actual_expense_records(dailyItemId)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_actual_expense_records_transactionId ON actual_expense_records(transactionId)");
            db.execSQL("CREATE TABLE IF NOT EXISTS expense_adjustment_history (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sessionId INTEGER NOT NULL, dailyItemId INTEGER, action TEXT NOT NULL, beforeSnapshot TEXT NOT NULL, afterSnapshot TEXT NOT NULL, reason TEXT NOT NULL, createdAt INTEGER NOT NULL, FOREIGN KEY(sessionId) REFERENCES daily_scenario_sessions(id) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(dailyItemId) REFERENCES daily_scenario_items(id) ON UPDATE NO ACTION ON DELETE SET NULL)");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_expense_adjustment_history_sessionId ON expense_adjustment_history(sessionId)");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_expense_adjustment_history_dailyItemId ON expense_adjustment_history(dailyItemId)");
        }
    };
    /**
     * v4: recurrence anchors. Additive only (two defaulted columns), then a data repair:
     * schedules that already drifted (31st → 28th) get their true anchor back from their earliest posted
     * entry, and their next date is moved onto the anchored day of the same month (nothing is re-posted).
     */
    public static final androidx.room.migration.Migration MIGRATION_3_4 = new androidx.room.migration.Migration(3, 4) {
        @Override public void migrate(androidx.sqlite.db.SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE recurring_transactions ADD COLUMN anchorDate TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE financial_reminders ADD COLUMN anchorDate TEXT NOT NULL DEFAULT ''");
            // Reminders post nothing, so there is no history to recover from: their due date is the anchor.
            db.execSQL("UPDATE financial_reminders SET anchorDate = dueDate");
            java.util.List<Object[]> schedules = new java.util.ArrayList<>();
            try (android.database.Cursor c = db.query("SELECT id, nextDate, frequency FROM recurring_transactions")) {
                while (c.moveToNext()) schedules.add(new Object[]{c.getLong(0), c.getString(1), c.getString(2)});
            }
            for (Object[] row : schedules) {
                long id = (Long) row[0];
                java.time.LocalDate next;
                try { next = java.time.LocalDate.parse((String) row[1]); }
                catch (RuntimeException invalid) { continue; } // leave anchor empty; nextDate stays the fallback
                String reference = "recurring:" + id + ":%";
                java.time.LocalDate earliest = null;
                try (android.database.Cursor c = db.query("SELECT MIN(date) FROM (SELECT date FROM income WHERE clientReference LIKE ?"
                        + " UNION ALL SELECT date FROM ledger_transactions WHERE clientReference LIKE ?)", new Object[]{reference, reference})) {
                    if (c.moveToFirst() && !c.isNull(0)) earliest = java.time.LocalDate.parse(c.getString(0));
                }
                java.time.LocalDate[] repaired = com.example.financebuddy.domain.RecurrenceEngine.recoverAnchor(next, earliest, (String) row[2]);
                db.execSQL("UPDATE recurring_transactions SET anchorDate = ?, nextDate = ? WHERE id = ?",
                        new Object[]{repaired[0].toString(), repaired[1].toString(), id});
            }
        }
    };
    public static final androidx.room.migration.Migration MIGRATION_1_2 = new androidx.room.migration.Migration(1, 2) {
        @Override public void migrate(androidx.sqlite.db.SupportSQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS scenario_plans (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, currency TEXT NOT NULL, startDate TEXT NOT NULL, weekdays INTEGER NOT NULL, monthlyDays INTEGER NOT NULL, customDates TEXT NOT NULL, hasIncome INTEGER NOT NULL, incomeMinor INTEGER NOT NULL, archived INTEGER NOT NULL, updatedAt INTEGER NOT NULL)");
            db.execSQL("CREATE TABLE IF NOT EXISTS scenario_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, scenarioId INTEGER NOT NULL, name TEXT NOT NULL, category TEXT NOT NULL, notes TEXT NOT NULL, frequency TEXT NOT NULL, customInterval INTEGER NOT NULL, position INTEGER NOT NULL, bestMinor INTEGER NOT NULL, realisticMinor INTEGER NOT NULL, worstMinor INTEGER NOT NULL, removed INTEGER NOT NULL, FOREIGN KEY(scenarioId) REFERENCES scenario_plans(id) ON UPDATE NO ACTION ON DELETE CASCADE)");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_scenario_items_scenarioId ON scenario_items(scenarioId)");
            db.execSQL("CREATE TABLE IF NOT EXISTS scenario_revisions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, scenarioId INTEGER NOT NULL, createdAt INTEGER NOT NULL, snapshot TEXT NOT NULL, FOREIGN KEY(scenarioId) REFERENCES scenario_plans(id) ON UPDATE NO ACTION ON DELETE CASCADE)");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_scenario_revisions_scenarioId ON scenario_revisions(scenarioId)");
            db.execSQL("CREATE TABLE IF NOT EXISTS scenario_actuals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, itemId INTEGER NOT NULL, transactionId INTEGER NOT NULL, estimatedMinor INTEGER NOT NULL, estimateType TEXT NOT NULL, category TEXT NOT NULL, itemName TEXT NOT NULL, FOREIGN KEY(itemId) REFERENCES scenario_items(id) ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(transactionId) REFERENCES ledger_transactions(id) ON UPDATE NO ACTION ON DELETE CASCADE)");
            db.execSQL("CREATE INDEX IF NOT EXISTS index_scenario_actuals_itemId ON scenario_actuals(itemId)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_scenario_actuals_transactionId ON scenario_actuals(transactionId)");
        }
    };
}

