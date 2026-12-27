package com.example.financebuddy.data;

import android.content.Context;
import android.database.Cursor;
import androidx.room.Room;
import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/**
 * Proves every upgrade path keeps existing records intact. Old databases are built from the exported
 * schemas in app/schemas, seeded with raw SQL (the entities only describe the current version),
 * migrated, then validated by Room against the exported schema of the target version.
 *
 * Every future version bump must add its paths here (e.g. 1→5, 3→5, 4→5).
 */
@RunWith(AndroidJUnit4.class)
public class MigrationTest {
    private static final String DB = "migration-test.db";
    private static final String[] V1_TABLES = {"users", "budgets", "budget_categories", "income", "ledger_transactions",
            "debts", "debt_payments", "savings_goals", "savings_contributions", "recurring_transactions", "financial_reminders"};
    private static final String[] V2_TABLES = {"scenario_plans", "scenario_items", "scenario_revisions", "scenario_actuals"};

    @Rule public final MigrationTestHelper helper =
            new MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), FinanceDatabase.class);

    @Test public void migrate1To2() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 1)) { seedVersion1(db); }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 2, true, FinanceDatabase.MIGRATION_1_2)) {
            assertVersion1DataIntact(db);
            assertForeignKeysValid(db);
        }
    }

    @Test public void migrate2To3() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 2)) { seedVersion1(db); seedVersion2(db); }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 3, true, FinanceDatabase.MIGRATION_2_3)) {
            assertVersion1DataIntact(db);
            assertVersion2DataIntact(db);
            assertForeignKeysValid(db);
        }
    }

    @Test public void migrate1To3() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 1)) { seedVersion1(db); }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 3, true,
                FinanceDatabase.MIGRATION_1_2, FinanceDatabase.MIGRATION_2_3)) {
            assertVersion1DataIntact(db);
            assertForeignKeysValid(db);
        }
    }

    @Test public void migrate3To4RepairsDriftedScheduleAndKeepsData() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 3)) {
            seedVersion1(db);
            seedVersion2(db);
            seedDriftedSchedule(db);
        }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 4, true, FinanceDatabase.MIGRATION_3_4)) {
            assertVersion2DataIntact(db);
            // Schedule 1 never posted: its next date is trusted as the anchor.
            assertEquals("2026-01-31", text(db, "SELECT anchorDate FROM recurring_transactions WHERE id = 1"));
            // Schedule 2 drifted 31 Jan → 28 Feb → 28 Mar; next was 28 Apr. Anchor recovered, next moved to 30 Apr.
            assertEquals("2026-01-31", text(db, "SELECT anchorDate FROM recurring_transactions WHERE id = 2"));
            assertEquals("2026-04-30", text(db, "SELECT nextDate FROM recurring_transactions WHERE id = 2"));
            // Schedule 3 was deliberately moved to the 5th: kept as the user set it.
            assertEquals("2026-04-05", text(db, "SELECT anchorDate FROM recurring_transactions WHERE id = 3"));
            assertEquals("2026-04-05", text(db, "SELECT nextDate FROM recurring_transactions WHERE id = 3"));
            assertEquals("2026-12-31", text(db, "SELECT anchorDate FROM financial_reminders WHERE id = 1"));
            assertEquals(7, count(db, "ledger_transactions"));   // repair posts and deletes nothing
            assertForeignKeysValid(db);
        }
    }

    @Test public void migrate1To4() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 1)) { seedVersion1(db); }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 4, true,
                FinanceDatabase.MIGRATION_1_2, FinanceDatabase.MIGRATION_2_3, FinanceDatabase.MIGRATION_3_4)) {
            assertVersion1DataIntact(db);
            assertEquals("2026-01-31", text(db, "SELECT anchorDate FROM recurring_transactions WHERE id = 1"));
            assertForeignKeysValid(db);
        }
    }

    // ---- v5: wallets, income sources, void, audit ----------------------------------------------------
    private static final androidx.room.migration.Migration[] ALL = {FinanceDatabase.MIGRATION_1_2, FinanceDatabase.MIGRATION_2_3,
            FinanceDatabase.MIGRATION_3_4, SchemaV5.MIGRATION_4_5, SchemaV6.MIGRATION_5_6, SchemaV7.MIGRATION_6_7, SchemaV8.MIGRATION_7_8, SchemaV9.MIGRATION_8_9, SchemaV10.MIGRATION_9_10};

    @Test public void migrate4To5CreatesWalletsAndKeepsEveryTotal() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 3)) { seedVersion1(db); seedVersion2(db); }
        helper.runMigrationsAndValidate(DB, 4, true, FinanceDatabase.MIGRATION_3_4).close();   // a real v4 file
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 5, true, SchemaV5.MIGRATION_4_5)) {
            assertVersion1DataIntact(db);
            assertVersion2DataIntact(db);
            assertWalletBackfill(db);
            assertForeignKeysValid(db);
        }
    }

    @Test public void migrate1To5() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 1)) { seedVersion1(db); }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 5, true, ALL)) {
            assertVersion1DataIntact(db);
            assertWalletBackfill(db);
            assertEquals("2026-01-31", text(db, "SELECT anchorDate FROM recurring_transactions WHERE id = 1"));
            assertForeignKeysValid(db);
        }
    }

    @Test public void migrate2To5() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 2)) { seedVersion1(db); seedVersion2(db); }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 5, true,
                FinanceDatabase.MIGRATION_2_3, FinanceDatabase.MIGRATION_3_4, SchemaV5.MIGRATION_4_5)) {
            assertVersion1DataIntact(db);
            assertVersion2DataIntact(db);
            assertForeignKeysValid(db);
        }
    }

    // ---- v6: plan income lines, variants, loans, budget links ---------------------------------------

    @Test public void migrate5To6TurnsPlanIncomeIntoALineAndRepaymentsIntoPrincipal() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 3)) { seedVersion1(db); seedVersion2(db); }
        helper.runMigrationsAndValidate(DB, 4, true, FinanceDatabase.MIGRATION_3_4).close();
        helper.runMigrationsAndValidate(DB, 5, true, SchemaV5.MIGRATION_4_5).close();   // a real v5 file
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 6, true, SchemaV6.MIGRATION_5_6)) {
            assertVersion1DataIntact(db);
            assertVersion2DataIntact(db);
            assertWalletBackfill(db);
            assertPlanAndLoanBackfill(db);
            assertForeignKeysValid(db);
        }
    }

    @Test public void migrate1To6() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 1)) { seedVersion1(db); }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 6, true, ALL)) {
            assertVersion1DataIntact(db);
            assertWalletBackfill(db);
            assertEquals(0, count(db, "scenario_incomes"));                       // no plans before v2
            assertEquals(200000, longValue(db, "SELECT principalMinor FROM debt_payments WHERE id = 1"));
            assertForeignKeysValid(db);
        }
    }

    @Test public void migrate2To6() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 2)) { seedVersion1(db); seedVersion2(db); }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 6, true,
                FinanceDatabase.MIGRATION_2_3, FinanceDatabase.MIGRATION_3_4, SchemaV5.MIGRATION_4_5, SchemaV6.MIGRATION_5_6)) {
            assertVersion1DataIntact(db);
            assertVersion2DataIntact(db);
            assertPlanAndLoanBackfill(db);
            assertForeignKeysValid(db);
        }
    }

    /** Running the v6 backfill twice (as a restore does after the migration) changes nothing. */
    @Test public void v6BackfillIsIdempotent() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 2)) { seedVersion1(db); seedVersion2(db); }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 6, true,
                FinanceDatabase.MIGRATION_2_3, FinanceDatabase.MIGRATION_3_4, SchemaV5.MIGRATION_4_5, SchemaV6.MIGRATION_5_6)) {
            SchemaV6.backfill(db);
            assertPlanAndLoanBackfill(db);
        }
    }

    private static void assertPlanAndLoanBackfill(SupportSQLiteDatabase db) {
        assertEquals(1, count(db, "scenario_incomes"));
        assertEquals("Expected income|MONTHLY|1|800000|800000|800000", text(db,
                "SELECT name || '|' || frequency || '|' || byMonthDay || '|' || minMinor || '|' || typicalMinor || '|' || maxMinor FROM scenario_incomes WHERE scenarioId = 1"));
        assertEquals(32, longValue(db, "SELECT length(incomeKey) FROM scenario_incomes"));
        assertEquals(0, longValue(db, "SELECT hasIncome + incomeMinor FROM scenario_plans WHERE id = 1"));   // one source of truth
        assertEquals("STANDALONE", text(db, "SELECT kind FROM scenario_plans WHERE id = 1"));
        assertEquals(0, longValue(db, "SELECT COUNT(*) FROM scenario_plans WHERE baseScenarioId IS NOT NULL OR bufferMinor <> 0"));
        assertEquals(200000, longValue(db, "SELECT principalMinor FROM debt_payments WHERE id = 1"));
        assertEquals(0, longValue(db, "SELECT interestMinor FROM debt_payments WHERE id = 1"));
        assertEquals(0, longValue(db, "SELECT COUNT(*) FROM budgets WHERE sourceScenarioId IS NOT NULL OR sourceCase <> ''"));
        for (String table : new String[]{"scenario_deltas", "debt_terms", "debt_installments"}) assertEquals(table, 0, count(db, table));
    }

    /** An orphan row aborts the upgrade and leaves the v4 database exactly as it was. */
    @Test public void orphanRowRollsBackTheWholeUpgrade() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 3)) { seedVersion1(db); }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 4, true, FinanceDatabase.MIGRATION_3_4)) {
            db.execSQL("PRAGMA foreign_keys = OFF");
            db.execSQL("INSERT INTO ledger_transactions (id, clientReference, createdAt, updatedAt, categoryId, amountMinor, currency, description, date, paymentMethod, notes, recurring, status)"
                    + " VALUES (99, 'orphan', 1, 1, 777, 1000, 'UGX', 'Orphan', '2026-12-08', 'Cash', '', 0, 'POSTED')");
        }
        try {
            helper.runMigrationsAndValidate(DB, 5, true, SchemaV5.MIGRATION_4_5).close();
            fail("The upgrade must stop on an orphan row");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("ledger_transactions"));
        }
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        try (android.database.sqlite.SQLiteDatabase raw = android.database.sqlite.SQLiteDatabase.openDatabase(
                context.getDatabasePath(DB).getPath(), null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY)) {
            assertEquals(4, raw.getVersion());
            try (Cursor c = raw.rawQuery("SELECT COUNT(*) FROM sqlite_master WHERE name = 'accounts'", null)) { c.moveToFirst(); assertEquals(0, c.getInt(0)); }
            try (Cursor c = raw.rawQuery("SELECT COUNT(*), SUM(amountMinor) FROM ledger_transactions WHERE currency = 'UGX'", null)) {
                c.moveToFirst(); assertEquals(4, c.getInt(0)); assertEquals(62500, c.getLong(1));
            }
        }
    }

    /** Wallets per currency from payment methods, opening balance 0; history snapshots; income sources. */
    private static void assertWalletBackfill(SupportSQLiteDatabase db) {
        assertEquals(4, count(db, "accounts"));        // UGX Cash, UGX Mobile Money, USD Cash, USD Bank
        assertEquals(0, longValue(db, "SELECT COALESCE(SUM(openingBalanceMinor), 0) FROM accounts"));
        String wallet = "SELECT a.name || '/' || a.currency FROM ledger_transactions t JOIN accounts a ON a.id = t.accountId WHERE t.id = ";
        assertEquals("Cash/UGX", text(db, wallet + 1));
        assertEquals("Mobile Money/UGX", text(db, wallet + 2));
        assertEquals("Mobile Money/UGX", text(db, wallet + 3));
        assertEquals("Bank/USD", text(db, wallet + 4));
        for (String table : new String[]{"ledger_transactions", "income", "debt_payments", "savings_contributions", "recurring_transactions"})
            assertEquals(table + " rows without a wallet", 0, longValue(db, "SELECT COUNT(*) FROM " + table + " WHERE accountId IS NULL"));
        assertEquals("Cash/USD", text(db, "SELECT a.name || '/' || a.currency FROM income i JOIN accounts a ON a.id = i.accountId WHERE i.id = 2"));
        assertEquals("2026-12-01", text(db, "SELECT openingDate FROM accounts WHERE name = 'Cash' AND currency = 'UGX'"));   // first real money row
        assertEquals("Transport", text(db, "SELECT categoryNameSnapshot FROM ledger_transactions WHERE id = 1"));
        assertEquals("", text(db, "SELECT categoryNameSnapshot FROM ledger_transactions WHERE id = 3"));
        assertEquals(2, count(db, "income_sources"));
        assertEquals("Salary", text(db, "SELECT s.name FROM income i JOIN income_sources s ON s.id = i.incomeSourceId WHERE i.id = 1"));
        assertEquals(0, longValue(db, "SELECT COALESCE(SUM(expectedTypicalMinor), 0) FROM income_sources"));   // nothing invented
        assertEquals("POSTED", text(db, "SELECT status FROM income WHERE id = 1"));
        assertEquals(0, count(db, "transfers"));
        assertEquals(0, count(db, "audit_log"));
    }

    // ---- v7: rolling budget periods -------------------------------------------------------------------

    @Test public void migrate6To7KeepsEveryBudgetOneOff() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 2)) { seedVersion1(db); seedVersion2(db); }
        helper.runMigrationsAndValidate(DB, 6, true, FinanceDatabase.MIGRATION_2_3, FinanceDatabase.MIGRATION_3_4, SchemaV5.MIGRATION_4_5, SchemaV6.MIGRATION_5_6).close();
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 7, true, SchemaV7.MIGRATION_6_7)) {
            assertVersion1DataIntact(db);
            assertVersion2DataIntact(db);
            assertPlanAndLoanBackfill(db);
            assertEquals(0, longValue(db, "SELECT COUNT(*) FROM budgets WHERE repeats <> 0"));
            assertEquals(0, count(db, "budget_periods"));
            assertEquals(0, count(db, "budget_period_categories"));
            assertForeignKeysValid(db);
        }
    }

    @Test public void migrate1To7() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 1)) { seedVersion1(db); }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 7, true, ALL)) {
            assertVersion1DataIntact(db);
            assertWalletBackfill(db);
            assertEquals(0, longValue(db, "SELECT COUNT(*) FROM budgets WHERE repeats <> 0"));
            assertForeignKeysValid(db);
        }
    }

    @Test public void migrate7To8LeavesEveryRecordUnimported() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 2)) { seedVersion1(db); seedVersion2(db); }
        helper.runMigrationsAndValidate(DB, 7, true, FinanceDatabase.MIGRATION_2_3, FinanceDatabase.MIGRATION_3_4, SchemaV5.MIGRATION_4_5, SchemaV6.MIGRATION_5_6, SchemaV7.MIGRATION_6_7).close();
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 8, true, SchemaV8.MIGRATION_7_8)) {
            assertVersion1DataIntact(db);
            assertVersion2DataIntact(db);
            assertEquals(0, longValue(db, "SELECT COUNT(*) FROM ledger_transactions WHERE importKey IS NOT NULL"));
            assertEquals(0, longValue(db, "SELECT COUNT(*) FROM income WHERE importKey IS NOT NULL"));
            assertForeignKeysValid(db);
        }
    }

    @Test public void migrate1To8() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 1)) { seedVersion1(db); }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 8, true, ALL)) {
            assertVersion1DataIntact(db);
            assertWalletBackfill(db);
            assertEquals(0, longValue(db, "SELECT COUNT(*) FROM ledger_transactions WHERE importKey IS NOT NULL"));
            assertForeignKeysValid(db);
        }
    }

    /**
     * v9: goal money becomes a reservation in a new "Savings (before update)" wallet. Every wallet that existed keeps
     * exactly the balance it had (old rule: contributions leave the wallet; new rule: they are transfers), and the
     * savings wallet holds what the goals had saved.
     */
    @Test public void migrate8To9MovesGoalMoneyWithoutChangingAnyWallet() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 2)) { seedVersion1(db); seedVersion2(db); }
        java.util.Map<Long, Long> before;
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 8, true, FinanceDatabase.MIGRATION_2_3, FinanceDatabase.MIGRATION_3_4,
                SchemaV5.MIGRATION_4_5, SchemaV6.MIGRATION_5_6, SchemaV7.MIGRATION_6_7, SchemaV8.MIGRATION_7_8)) {
            before = walletBalances(db, true);
        }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 9, true, SchemaV9.MIGRATION_8_9)) {
            assertVersion1DataIntact(db);
            assertVersion2DataIntact(db);
            java.util.Map<Long, Long> after = walletBalances(db, false);
            for (java.util.Map.Entry<Long, Long> e : before.entrySet()) assertEquals("wallet " + e.getKey(), e.getValue(), after.get(e.getKey()));
            long savings = longValue(db, "SELECT id FROM accounts WHERE type = 'SAVINGS' AND currency = 'UGX'");
            assertEquals(SchemaV9.SAVINGS_WALLET, text(db, "SELECT name FROM accounts WHERE id = " + savings));
            assertEquals(0, longValue(db, "SELECT liquid FROM accounts WHERE id = " + savings));      // not free money
            assertEquals(150000, (long) after.get(savings));                                           // = the goal's 150,000
            assertEquals(150000, longValue(db, "SELECT SUM(amountMinor) FROM reservations WHERE goalId = 1 AND accountId = " + savings + " AND status = 'ACTIVE'"));
            assertEquals(savings, longValue(db, "SELECT fundAccountId FROM savings_goals WHERE id = 1"));
            assertEquals(2, longValue(db, "SELECT COUNT(*) FROM transfers WHERE clientReference LIKE 'v9-contribution-%'"));
            assertEquals(1, longValue(db, "SELECT position FROM savings_goals WHERE id = 1"));         // = priority
            assertEquals(0, longValue(db, "SELECT COUNT(*) FROM debts WHERE borrowedDate = ''"));
            assertEquals(0, longValue(db, "SELECT COUNT(*) FROM scenario_plans WHERE planType <> 'WHAT_IF'"));
            assertEquals(150000, longValue(db, "SELECT currentMinor FROM savings_goals WHERE id = 1"));
            assertForeignKeysValid(db);
        }
    }

    @Test public void migrate1To9() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 1)) { seedVersion1(db); }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 9, true, ALL)) {
            assertVersion1DataIntact(db);
            assertEquals(150000, longValue(db, "SELECT SUM(amountMinor) FROM reservations WHERE goalId = 1"));
            assertForeignKeysValid(db);
        }
    }

    /** v10: every budget's names join one list; nothing is removed and every link and amount stays. */
    @Test public void migrate9To10JoinsCategoriesIntoOneList() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 1)) {
            seedVersion1(db);
            db.execSQL("INSERT INTO budget_categories VALUES (3,1,1,2,' transport ',5000,0,'FIXED','ACTIVE')");   // the same name in another budget
        }
        java.util.Map<Long, Long> before;
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 9, true, ALL)) { before = walletBalances(db, false); }
        try (SupportSQLiteDatabase db = helper.runMigrationsAndValidate(DB, 10, true, SchemaV10.MIGRATION_9_10)) {
            assertEquals(3, count(db, "budget_categories"));
            assertEquals(4, count(db, "ledger_transactions"));
            assertEquals(before, walletBalances(db, false));
            assertEquals("12 starters (Transport is one of them) + Food", Categories.STARTERS.size() + 1, count(db, "categories"));
            long transport = longValue(db, "SELECT id FROM categories WHERE nameKey = 'transport'"), food = longValue(db, "SELECT id FROM categories WHERE nameKey = 'food'");
            assertEquals(2, longValue(db, "SELECT COUNT(*) FROM budget_categories WHERE globalCategoryId = " + transport));
            assertEquals(transport, longValue(db, "SELECT globalCategoryId FROM ledger_transactions WHERE id = 1"));
            assertEquals(food, longValue(db, "SELECT globalCategoryId FROM ledger_transactions WHERE id = 2"));
            assertEquals(2, longValue(db, "SELECT categoryId FROM ledger_transactions WHERE id = 2"));
            assertEquals(2, longValue(db, "SELECT COUNT(*) FROM ledger_transactions WHERE globalCategoryId IS NULL"));   // the two uncategorised ones
            assertEquals(transport, longValue(db, "SELECT globalCategoryId FROM recurring_transactions WHERE id = 1"));
            assertEquals(1500000, sum(db, "income", "UGX"));
            assertEquals(61500, sum(db, "ledger_transactions", "UGX"));
            assertForeignKeysValid(db);
        }
    }

    /** Wallet balances straight from SQL, by the pre-v9 rule (savings leave the wallet) or the v9 rule (they do not). */
    private static java.util.Map<Long, Long> walletBalances(SupportSQLiteDatabase db, boolean savingsLeave) {
        java.util.Map<Long, Long> result = new java.util.HashMap<>();
        try (android.database.Cursor c = db.query("SELECT a.id, a.openingBalanceMinor"
                + " + COALESCE((SELECT SUM(amountMinor) FROM income WHERE accountId = a.id AND status = 'POSTED'), 0)"
                + " - COALESCE((SELECT SUM(amountMinor) FROM ledger_transactions WHERE accountId = a.id AND status = 'POSTED'), 0)"
                + " - COALESCE((SELECT SUM(amountMinor) FROM debt_payments WHERE accountId = a.id), 0)"
                + (savingsLeave ? " - COALESCE((SELECT SUM(amountMinor) FROM savings_contributions WHERE accountId = a.id), 0)" : "")
                + " + COALESCE((SELECT SUM(amountMinor) FROM transfers WHERE toAccountId = a.id AND status = 'POSTED'), 0)"
                + " - COALESCE((SELECT SUM(amountMinor) FROM transfers WHERE fromAccountId = a.id AND status = 'POSTED'), 0)"
                + " FROM accounts a")) {
            while (c.moveToNext()) result.put(c.getLong(0), c.getLong(1));
        }
        return result;
    }

    /** The real app database (Room's identity hash and DAO queries) opens on a migrated file. */
    @Test public void roomOpensMigratedDatabase() throws Exception {
        try (SupportSQLiteDatabase db = helper.createDatabase(DB, 1)) { seedVersion1(db); }
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        FinanceDatabase room = Room.databaseBuilder(context, FinanceDatabase.class, DB)
                .addMigrations(ALL)
                .allowMainThreadQueries().build();
        try {
            assertNotNull(room.dao().getRecurringTransaction(1));
            assertEquals("2026-01-31", room.dao().getRecurringTransaction(1).nextDate);
            assertEquals("2026-01-31", room.dao().getRecurringTransaction(1).anchorDate);
            assertNotNull(room.dao().getBudget(2));
            assertEquals("ARCHIVED", room.dao().getBudget(2).status);
            assertNotNull(room.dao().getTransaction(2).accountId);
            assertEquals("Groceries", room.dao().getTransaction(2).description);
        } finally {
            room.close();
        }
    }

    // ---- seeds -------------------------------------------------------------------------------

    /** Realistic v1 rows: two currencies, Cash/Mobile Money/Bank, an archived budget, an uncategorised
     *  expense, a percentage category, signed savings, a debt with a payment, a 31st-of-month schedule. */
    private static void seedVersion1(SupportSQLiteDatabase db) {
        db.execSQL("INSERT INTO users VALUES (1, 1, 1, 'Owner', 'UGX')");
        db.execSQL("INSERT INTO budgets VALUES (1,1,1,1,'December','', 'MONTHLY','UGX','2026-12-01','2026-12-31','ACTIVE',1500000,200000,100000)");
        db.execSQL("INSERT INTO budgets VALUES (2,1,1,NULL,'Trip','', 'CUSTOM','USD','2026-06-01','2026-06-30','ARCHIVED',120000,0,0)");
        db.execSQL("INSERT INTO budget_categories VALUES (1,1,1,1,'Transport',300000,0,'FIXED','ACTIVE')");
        db.execSQL("INSERT INTO budget_categories VALUES (2,1,1,1,'Food',0,3333,'PERCENTAGE','ACTIVE')");
        db.execSQL("INSERT INTO income VALUES (1,'inc-1',1,1,1,1,1500000,'UGX','Salary','2026-12-01','MONTHLY','')");
        db.execSQL("INSERT INTO income VALUES (2,'inc-2',1,1,NULL,2,120000,'USD','Freelance','2026-06-02','ONCE','')");
        db.execSQL("INSERT INTO ledger_transactions VALUES (1,'tx-1',1,1,1,1,1,14000,'UGX','Taxi','2026-12-02','Cash','',0,'POSTED')");
        db.execSQL("INSERT INTO ledger_transactions VALUES (2,'tx-2',1,1,1,1,2,45000,'UGX','Groceries','2026-12-03','Mobile Money','',0,'POSTED')");
        db.execSQL("INSERT INTO ledger_transactions VALUES (3,'tx-3',1,1,NULL,NULL,NULL,2500,'UGX','Airtime','2026-12-04','Mobile Money','',0,'POSTED')");
        db.execSQL("INSERT INTO ledger_transactions VALUES (4,'tx-4',1,1,NULL,2,NULL,4550,'USD','Hotel deposit','2026-06-03','Bank transfer','',0,'POSTED')");
        db.execSQL("INSERT INTO debts VALUES (1,1,1,1,1,'SACCO','UGX',1000000,800000,2400,'2027-06-30',100000,'MONTHLY',1,'ACTIVE')");
        db.execSQL("INSERT INTO debt_payments VALUES (1,'pay-1',1,1,1,1,200000,'UGX','2026-12-05','')");
        db.execSQL("INSERT INTO savings_goals VALUES (1,1,1,1,1,'Emergency fund','UGX',3000000,150000,'2027-12-31',1,100000,'ACTIVE')");
        db.execSQL("INSERT INTO savings_contributions VALUES (1,'sav-1',1,1,1,1,200000,'UGX','2026-12-06','')");
        db.execSQL("INSERT INTO savings_contributions VALUES (2,'sav-2',1,1,1,1,-50000,'UGX','2026-12-07','Withdrawal')");
        db.execSQL("INSERT INTO recurring_transactions VALUES (1,1,1,1,1,1,'Rent','EXPENSE',500000,'UGX','MONTHLY','2026-01-31',1,'ACTIVE')");
        db.execSQL("INSERT INTO financial_reminders VALUES (1,1,1,1,1,1,1,'Pay SACCO','BILL','2026-12-31','MONTHLY',1,'ACTIVE')");
    }

    /** Pre-v4 drift: a 31st schedule that posted 31 Jan, 28 Feb, 28 Mar; plus one moved by the user to the 5th. */
    private static void seedDriftedSchedule(SupportSQLiteDatabase db) {
        db.execSQL("INSERT INTO recurring_transactions VALUES (2,1,1,NULL,NULL,NULL,'Rent','EXPENSE',500000,'UGX','MONTHLY','2026-04-28',1,'ACTIVE')");
        db.execSQL("INSERT INTO ledger_transactions VALUES (5,'recurring:2:2026-01-31',1,1,NULL,NULL,NULL,500000,'UGX','Rent','2026-01-31','Cash','',1,'POSTED')");
        db.execSQL("INSERT INTO ledger_transactions VALUES (6,'recurring:2:2026-02-28',1,1,NULL,NULL,NULL,500000,'UGX','Rent','2026-02-28','Cash','',1,'POSTED')");
        db.execSQL("INSERT INTO ledger_transactions VALUES (7,'recurring:2:2026-03-28',1,1,NULL,NULL,NULL,500000,'UGX','Rent','2026-03-28','Cash','',1,'POSTED')");
        db.execSQL("INSERT INTO recurring_transactions VALUES (3,1,1,NULL,NULL,NULL,'School fees','EXPENSE',300000,'UGX','MONTHLY','2026-04-05',1,'ACTIVE')");
        db.execSQL("INSERT INTO income VALUES (3,'recurring:3:2026-01-31',1,1,NULL,NULL,300000,'UGX','School fees','2026-01-31','MONTHLY','')");
    }

    private static void seedVersion2(SupportSQLiteDatabase db) {
        db.execSQL("INSERT INTO scenario_plans VALUES (1,'Work day','UGX','2026-12-14',31,22,'',1,800000,0,1)");
        db.execSQL("INSERT INTO scenario_items VALUES (1,1,'Taxi','Transport','',  'DAILY',1,0,8000,10000,14000,0)");
        db.execSQL("INSERT INTO scenario_items VALUES (2,1,'Lunch','Food','', 'DAILY',1,1,3000,4000,6000,0)");
        db.execSQL("INSERT INTO scenario_revisions VALUES (1,1,1,'{\"items\":2}')");
        db.execSQL("INSERT INTO scenario_actuals VALUES (1,1,1,10000,'REALISTIC','Transport','Taxi')");
    }

    // ---- assertions ----------------------------------------------------------------------------

    private static void assertVersion1DataIntact(SupportSQLiteDatabase db) {
        int[] expected = {1, 2, 2, 2, 4, 1, 1, 1, 2, 1, 1};
        for (int i = 0; i < V1_TABLES.length; i++)
            assertEquals("row count of " + V1_TABLES[i], expected[i], count(db, V1_TABLES[i]));
        // Per-currency totals must be identical after migration: no amount may change or move currency.
        assertEquals(1500000, sum(db, "income", "UGX"));
        assertEquals(120000, sum(db, "income", "USD"));
        assertEquals(61500, sum(db, "ledger_transactions", "UGX"));
        assertEquals(4550, sum(db, "ledger_transactions", "USD"));
        assertEquals(200000, sum(db, "debt_payments", "UGX"));
        assertEquals(150000, sum(db, "savings_contributions", "UGX"));
        assertEquals(800000, longValue(db, "SELECT outstandingMinor FROM debts WHERE id = 1"));
        assertEquals(150000, longValue(db, "SELECT currentMinor FROM savings_goals WHERE id = 1"));
        assertEquals(0, longValue(db, "SELECT COUNT(*) FROM ledger_transactions WHERE id = 3 AND categoryId IS NOT NULL"));
        assertEquals("2026-01-31", text(db, "SELECT nextDate FROM recurring_transactions WHERE id = 1"));
        assertEquals("ARCHIVED", text(db, "SELECT status FROM budgets WHERE id = 2"));
    }

    private static void assertVersion2DataIntact(SupportSQLiteDatabase db) {
        int[] expected = {1, 2, 1, 1};
        for (int i = 0; i < V2_TABLES.length; i++)
            assertEquals("row count of " + V2_TABLES[i], expected[i], count(db, V2_TABLES[i]));
        assertEquals(14000, longValue(db, "SELECT SUM(realisticMinor) FROM scenario_items"));
        assertEquals(10000, longValue(db, "SELECT estimatedMinor FROM scenario_actuals WHERE id = 1"));
    }

    private static void assertForeignKeysValid(SupportSQLiteDatabase db) {
        try (Cursor c = db.query("PRAGMA foreign_key_check")) {
            assertEquals("foreign key violations after migration", 0, c.getCount());
        }
    }

    private static long count(SupportSQLiteDatabase db, String table) { return longValue(db, "SELECT COUNT(*) FROM " + table); }
    private static long sum(SupportSQLiteDatabase db, String table, String currency) {
        return longValue(db, "SELECT COALESCE(SUM(amountMinor), 0) FROM " + table + " WHERE currency = '" + currency + "'");
    }
    private static long longValue(SupportSQLiteDatabase db, String sql) {
        try (Cursor c = db.query(sql)) { assertTrue(c.moveToFirst()); return c.getLong(0); }
    }
    private static String text(SupportSQLiteDatabase db, String sql) {
        try (Cursor c = db.query(sql)) { assertTrue(c.moveToFirst()); return c.getString(0); }
    }
}
