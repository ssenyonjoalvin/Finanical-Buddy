package com.example.financebuddy.data;

import android.database.Cursor;
import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * Schema v5: wallets, transfers, user-entered mobile-money fees, income sources, void instead of delete,
 * category-name snapshots, audit log, scenario item keys and day-of-month.
 *
 * Additive only: every existing row keeps its values. The backfill links old rows to automatically created
 * wallets (opening balance 0, so every total stays exactly what it was) and is shared with backup restore,
 * so a restored older backup ends up identical to a migrated database.
 */
public final class SchemaV5 {
    private SchemaV5() {}

    public static final Migration MIGRATION_4_5 = new Migration(4, 5) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            createTables(db);
            addColumns(db);
            backfill(db);
            createIndexesAfterBackfill(db);
            assertForeignKeys(db);
        }
    };

    /** SQL copied from Room's generated schema (app/schemas/.../5.json) so migrated and fresh databases match. */
    static void createTables(SupportSQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `accounts` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `clientReference` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `provider` TEXT NOT NULL DEFAULT '', `currency` TEXT NOT NULL, `openingBalanceMinor` INTEGER NOT NULL DEFAULT 0, `openingDate` TEXT NOT NULL, `liquid` INTEGER NOT NULL DEFAULT 1, `status` TEXT NOT NULL DEFAULT 'ACTIVE', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_accounts_clientReference` ON `accounts` (`clientReference`)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_accounts_name_currency` ON `accounts` (`name`, `currency`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `transfers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `clientReference` TEXT NOT NULL, `fromAccountId` INTEGER NOT NULL, `toAccountId` INTEGER NOT NULL, `amountMinor` INTEGER NOT NULL, `feeMinor` INTEGER NOT NULL DEFAULT 0, `feeTransactionId` INTEGER, `currency` TEXT NOT NULL, `date` TEXT NOT NULL, `notes` TEXT NOT NULL DEFAULT '', `status` TEXT NOT NULL DEFAULT 'POSTED', `voidedAt` INTEGER, `voidReason` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`fromAccountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`toAccountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`feeTransactionId`) REFERENCES `ledger_transactions`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_transfers_clientReference` ON `transfers` (`clientReference`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_fromAccountId` ON `transfers` (`fromAccountId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_transfers_toAccountId` ON `transfers` (`toAccountId`)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_transfers_feeTransactionId` ON `transfers` (`feeTransactionId`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `mobile_money_fee_bands` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `provider` TEXT NOT NULL, `operation` TEXT NOT NULL, `currency` TEXT NOT NULL, `minAmountMinor` INTEGER NOT NULL, `maxAmountMinor` INTEGER NOT NULL, `feeMinor` INTEGER NOT NULL, `effectiveFrom` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_mobile_money_fee_bands_provider_operation_currency_minAmountMinor_effectiveFrom` ON `mobile_money_fee_bands` (`provider`, `operation`, `currency`, `minAmountMinor`, `effectiveFrom`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `income_sources` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `currency` TEXT NOT NULL, `kind` TEXT NOT NULL DEFAULT 'OTHER', `accountId` INTEGER, `expectedMinMinor` INTEGER NOT NULL DEFAULT 0, `expectedTypicalMinor` INTEGER NOT NULL DEFAULT 0, `expectedMaxMinor` INTEGER NOT NULL DEFAULT 0, `status` TEXT NOT NULL DEFAULT 'ACTIVE', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_income_sources_name_currency` ON `income_sources` (`name`, `currency`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_income_sources_accountId` ON `income_sources` (`accountId`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `audit_log` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `entityTable` TEXT NOT NULL, `entityId` INTEGER NOT NULL, `action` TEXT NOT NULL, `beforeJson` TEXT NOT NULL DEFAULT '', `afterJson` TEXT NOT NULL DEFAULT '', `reason` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_log_entityTable_entityId` ON `audit_log` (`entityTable`, `entityId`)");
    }

    private static final String ACCOUNT_FK = " REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT";

    static void addColumns(SupportSQLiteDatabase db) {
        for (String table : new String[]{"ledger_transactions", "income", "debt_payments", "savings_contributions", "recurring_transactions"}) {
            db.execSQL("ALTER TABLE `" + table + "` ADD COLUMN `accountId` INTEGER" + ACCOUNT_FK);
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_" + table + "_accountId` ON `" + table + "` (`accountId`)");
        }
        db.execSQL("ALTER TABLE `ledger_transactions` ADD COLUMN `categoryNameSnapshot` TEXT NOT NULL DEFAULT ''");
        db.execSQL("ALTER TABLE `ledger_transactions` ADD COLUMN `voidedAt` INTEGER");
        db.execSQL("ALTER TABLE `ledger_transactions` ADD COLUMN `voidReason` TEXT NOT NULL DEFAULT ''");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_ledger_transactions_currency_date` ON `ledger_transactions` (`currency`, `date`)");
        db.execSQL("ALTER TABLE `income` ADD COLUMN `incomeSourceId` INTEGER REFERENCES `income_sources`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT");
        db.execSQL("ALTER TABLE `income` ADD COLUMN `status` TEXT NOT NULL DEFAULT 'POSTED'");
        db.execSQL("ALTER TABLE `income` ADD COLUMN `voidedAt` INTEGER");
        db.execSQL("ALTER TABLE `income` ADD COLUMN `voidReason` TEXT NOT NULL DEFAULT ''");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_income_incomeSourceId` ON `income` (`incomeSourceId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_income_currency_date` ON `income` (`currency`, `date`)");
        db.execSQL("ALTER TABLE `scenario_items` ADD COLUMN `itemKey` TEXT NOT NULL DEFAULT ''");
        db.execSQL("ALTER TABLE `scenario_items` ADD COLUMN `byMonthDay` INTEGER NOT NULL DEFAULT 0");
    }

    /** Wallet that an expense's payment method maps to. "Other" and anything unknown go to Cash. */
    static String walletFor(String paymentMethod) {
        if ("Mobile Money".equals(paymentMethod)) return "Mobile Money";
        if ("Bank transfer".equals(paymentMethod) || "Debit card".equals(paymentMethod)) return "Bank";
        return "Cash";
    }

    /**
     * Idempotent: only fills rows that are still empty, so it is safe after a restore as well as in the
     * migration. Every wallet starts at 0, so all-time balances equal today's all-time available cash.
     */
    static void backfill(SupportSQLiteDatabase db) {
        long now = System.currentTimeMillis();
        // Only rows still without a wallet create one, so a restore of a v5 backup adds nothing.
        String moneyRows = "SELECT currency, date FROM income WHERE accountId IS NULL UNION ALL SELECT currency, date FROM ledger_transactions WHERE accountId IS NULL"
                + " UNION ALL SELECT currency, date FROM debt_payments WHERE accountId IS NULL UNION ALL SELECT currency, date FROM savings_contributions WHERE accountId IS NULL";
        // Cash for every currency used, opened on its first money movement; Mobile Money / Bank only where the
        // payment method already says so. A currency used only by a schedule opens on the schedule's next date.
        db.execSQL("INSERT OR IGNORE INTO accounts (clientReference, name, type, currency, openingDate, createdAt, updatedAt)"
                + " SELECT 'v5:Cash:' || currency, 'Cash', 'CASH', currency, MIN(date), " + now + ", " + now
                + " FROM (" + moneyRows + ") GROUP BY currency");
        db.execSQL("INSERT OR IGNORE INTO accounts (clientReference, name, type, currency, openingDate, createdAt, updatedAt)"
                + " SELECT 'v5:Cash:' || currency, 'Cash', 'CASH', currency, MIN(nextDate), " + now + ", " + now
                + " FROM recurring_transactions WHERE accountId IS NULL GROUP BY currency");
        db.execSQL("INSERT OR IGNORE INTO accounts (clientReference, name, type, currency, openingDate, createdAt, updatedAt)"
                + " SELECT 'v5:Mobile Money:' || currency, 'Mobile Money', 'MOBILE_MONEY', currency, MIN(date), " + now + ", " + now
                + " FROM ledger_transactions WHERE paymentMethod = 'Mobile Money' AND accountId IS NULL GROUP BY currency");
        db.execSQL("INSERT OR IGNORE INTO accounts (clientReference, name, type, currency, openingDate, createdAt, updatedAt)"
                + " SELECT 'v5:Bank:' || currency, 'Bank', 'BANK', currency, MIN(date), " + now + ", " + now
                + " FROM ledger_transactions WHERE paymentMethod IN ('Bank transfer', 'Debit card') AND accountId IS NULL GROUP BY currency");
        db.execSQL("UPDATE ledger_transactions SET accountId = (SELECT a.id FROM accounts a WHERE a.currency = ledger_transactions.currency AND a.name ="
                + " CASE WHEN paymentMethod = 'Mobile Money' THEN 'Mobile Money' WHEN paymentMethod IN ('Bank transfer', 'Debit card') THEN 'Bank' ELSE 'Cash' END)"
                + " WHERE accountId IS NULL");
        for (String table : new String[]{"income", "debt_payments", "savings_contributions", "recurring_transactions"})
            db.execSQL("UPDATE " + table + " SET accountId = (SELECT a.id FROM accounts a WHERE a.currency = " + table + ".currency AND a.name = 'Cash')"
                    + " WHERE accountId IS NULL");
        // History keeps the category name it was recorded under.
        db.execSQL("UPDATE ledger_transactions SET categoryNameSnapshot = COALESCE((SELECT c.name FROM budget_categories c"
                + " WHERE c.id = ledger_transactions.categoryId), '') WHERE categoryNameSnapshot = ''");
        // Income sources from the names already typed; expectations stay 0 (unknown) until the user sets them.
        db.execSQL("INSERT OR IGNORE INTO income_sources (name, currency, createdAt, updatedAt)"
                + " SELECT DISTINCT trim(source), currency, " + now + ", " + now + " FROM income WHERE trim(source) <> ''");
        db.execSQL("UPDATE income SET incomeSourceId = (SELECT s.id FROM income_sources s WHERE s.name = trim(income.source)"
                + " AND s.currency = income.currency) WHERE incomeSourceId IS NULL");
        db.execSQL("UPDATE scenario_items SET itemKey = lower(hex(randomblob(16))) WHERE itemKey = ''");
    }

    static void createIndexesAfterBackfill(SupportSQLiteDatabase db) {
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_scenario_items_itemKey` ON `scenario_items` (`itemKey`)");
    }

    /** Any orphan row aborts the migration; Room then rolls back and the v4 database stays as it was. */
    static void assertForeignKeys(SupportSQLiteDatabase db) {
        try (Cursor c = db.query("PRAGMA foreign_key_check")) {
            if (c.moveToFirst()) throw new IllegalStateException("Upgrade stopped: record " + c.getLong(1) + " in " + c.getString(0)
                    + " points to a missing " + c.getString(2) + " row. Your data is unchanged.");
        }
    }
}
