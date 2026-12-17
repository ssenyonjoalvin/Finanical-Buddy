package com.example.financebuddy.data;

import android.database.Cursor;
import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * Schema v9 (refocus): reservations, wishlist, annual plans, and the goal, debt and routine fields.
 *
 * <p>The savings model changes. Before v9 a goal contribution took money out of its wallet, and that money was in
 * no wallet. From v9 saving is a reservation inside a wallet, and wallet balances no longer subtract
 * contributions. To keep every existing balance identical, {@link #moveGoalMoney} turns each past contribution
 * into a transfer to a new "Savings (before update)" wallet (one per currency, not counted as free money). Each
 * goal's saved amount then becomes a reservation on that wallet. Contributions stay as read-only history.
 */
public final class SchemaV9 {
    private SchemaV9() {}

    public static final String SAVINGS_WALLET = "Savings (before update)";

    public static final Migration MIGRATION_8_9 = new Migration(8, 9) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            createTables(db);
            db.execSQL("ALTER TABLE `savings_goals` ADD COLUMN `description` TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE `savings_goals` ADD COLUMN `notes` TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE `savings_goals` ADD COLUMN `position` INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE `savings_goals` ADD COLUMN `planId` INTEGER");
            db.execSQL("ALTER TABLE `savings_goals` ADD COLUMN `fundAccountId` INTEGER");
            db.execSQL("ALTER TABLE `debts` ADD COLUMN `description` TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE `debts` ADD COLUMN `borrowedDate` TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE `debts` ADD COLUMN `position` INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE `debts` ADD COLUMN `completedAt` INTEGER");
            db.execSQL("ALTER TABLE `scenario_plans` ADD COLUMN `planType` TEXT NOT NULL DEFAULT 'WHAT_IF'");
            db.execSQL("ALTER TABLE `scenario_plans` ADD COLUMN `days` INTEGER NOT NULL DEFAULT 0");
            db.execSQL("ALTER TABLE `scenario_items` ADD COLUMN `accountId` INTEGER");
            db.execSQL("ALTER TABLE `actual_expense_records` ADD COLUMN `accountId` INTEGER");
            backfill(db);
            SchemaV5.assertForeignKeys(db);
        }
    };

    /** SQL copied from Room's generated schema (app/schemas/.../9.json) so migrated and fresh databases match. */
    static void createTables(SupportSQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `annual_plans` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `year` INTEGER NOT NULL, `title` TEXT NOT NULL, `notes` TEXT NOT NULL, `status` TEXT NOT NULL, `startSnapshot` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_annual_plans_year` ON `annual_plans` (`year`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `wishlist_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `clientReference` TEXT NOT NULL, `planId` INTEGER, `name` TEXT NOT NULL, `description` TEXT NOT NULL, `estimatedMinor` INTEGER NOT NULL, `currency` TEXT NOT NULL, `priority` INTEGER NOT NULL, `position` INTEGER NOT NULL, `addedDate` TEXT NOT NULL, `status` TEXT NOT NULL, `goalId` INTEGER, `transactionId` INTEGER, `purchasedDate` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`planId`) REFERENCES `annual_plans`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`goalId`) REFERENCES `savings_goals`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`transactionId`) REFERENCES `ledger_transactions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_wishlist_items_clientReference` ON `wishlist_items` (`clientReference`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_wishlist_items_planId` ON `wishlist_items` (`planId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_wishlist_items_goalId` ON `wishlist_items` (`goalId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_wishlist_items_transactionId` ON `wishlist_items` (`transactionId`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `reservations` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `clientReference` TEXT NOT NULL, `accountId` INTEGER NOT NULL, `currency` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `date` TEXT NOT NULL, `purpose` TEXT NOT NULL, `goalId` INTEGER, `debtId` INTEGER, `label` TEXT NOT NULL, `notes` TEXT NOT NULL, `incomeId` INTEGER, `spentTransactionId` INTEGER, `spentPaymentId` INTEGER, `status` TEXT NOT NULL, `voidReason` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`goalId`) REFERENCES `savings_goals`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`debtId`) REFERENCES `debts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , FOREIGN KEY(`incomeId`) REFERENCES `income`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`spentTransactionId`) REFERENCES `ledger_transactions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL , FOREIGN KEY(`spentPaymentId`) REFERENCES `debt_payments`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_reservations_clientReference` ON `reservations` (`clientReference`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_reservations_accountId` ON `reservations` (`accountId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_reservations_goalId` ON `reservations` (`goalId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_reservations_debtId` ON `reservations` (`debtId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_reservations_incomeId` ON `reservations` (`incomeId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_reservations_spentTransactionId` ON `reservations` (`spentTransactionId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_reservations_spentPaymentId` ON `reservations` (`spentPaymentId`)");
    }

    /** Fills the new columns and moves goal money. Also run when a format-8 (or older) backup is restored. */
    static void backfill(SupportSQLiteDatabase db) {
        db.execSQL("UPDATE savings_goals SET position = priority");
        db.execSQL("UPDATE debts SET position = priority");
        db.execSQL("UPDATE debts SET borrowedDate = date(createdAt / 1000, 'unixepoch') WHERE borrowedDate = ''");
        db.execSQL("UPDATE debts SET completedAt = updatedAt WHERE status = 'COMPLETED' AND completedAt IS NULL");
        moveGoalMoney(db);
    }

    static void moveGoalMoney(SupportSQLiteDatabase db) {
        long now = System.currentTimeMillis();
        String today = java.time.LocalDate.now().toString();
        java.util.List<String> currencies = new java.util.ArrayList<>();
        try (Cursor c = db.query("SELECT currency FROM savings_goals WHERE currentMinor <> 0 UNION SELECT currency FROM savings_contributions WHERE accountId IS NOT NULL")) {
            while (c.moveToNext()) currencies.add(c.getString(0));
        }
        for (String currency : currencies) {
            long saved = scalar(db, "SELECT COALESCE(SUM(currentMinor), 0) FROM savings_goals WHERE currency = ?", currency);
            long moved = scalar(db, "SELECT COALESCE(SUM(amountMinor), 0) FROM savings_contributions WHERE currency = ? AND accountId IS NOT NULL", currency);
            String opened = text(db, "SELECT MIN(date) FROM savings_contributions WHERE currency = ?", currency);
            String name = SAVINGS_WALLET;
            for (int n = 2; scalar(db, "SELECT COUNT(*) FROM accounts WHERE name = ? AND currency = ?", name, currency) > 0; n++) name = SAVINGS_WALLET + " " + n;
            // Opening balance: savings that never left a wallet (normally 0, since goals start empty).
            db.execSQL("INSERT INTO accounts (clientReference, name, type, provider, currency, openingBalanceMinor, openingDate, liquid, status, createdAt, updatedAt)"
                            + " VALUES (?, ?, 'SAVINGS', '', ?, ?, ?, 0, ?, ?, ?)",
                    new Object[]{"v9-savings-" + currency, name, currency, Math.max(0, saved - moved), opened == null ? today : opened, saved > 0 ? "ACTIVE" : "ARCHIVED", now, now});
            long wallet = scalar(db, "SELECT id FROM accounts WHERE clientReference = ?", "v9-savings-" + currency);
            db.execSQL("INSERT INTO transfers (clientReference, fromAccountId, toAccountId, amountMinor, feeMinor, feeTransactionId, currency, date, notes, status, voidedAt, voidReason, createdAt, updatedAt)"
                            + " SELECT 'v9-contribution-' || c.clientReference,"
                            + " CASE WHEN c.amountMinor > 0 THEN c.accountId ELSE ? END, CASE WHEN c.amountMinor > 0 THEN ? ELSE c.accountId END,"
                            + " ABS(c.amountMinor), 0, NULL, c.currency, c.date, (CASE WHEN c.amountMinor > 0 THEN 'Saved for ' ELSE 'Taken from ' END) || g.name,"
                            + " 'POSTED', NULL, '', c.createdAt, c.updatedAt"
                            + " FROM savings_contributions c JOIN savings_goals g ON g.id = c.goalId WHERE c.currency = ? AND c.accountId IS NOT NULL",
                    new Object[]{wallet, wallet, currency});
            db.execSQL("INSERT INTO reservations (clientReference, accountId, currency, amountMinor, date, purpose, goalId, debtId, label, notes, incomeId, spentTransactionId, spentPaymentId, status, voidReason, createdAt, updatedAt)"
                            + " SELECT 'v9-goal-' || id, ?, currency, currentMinor, ?, 'GOAL', id, NULL, name, '', NULL, NULL, NULL, 'ACTIVE', '', ?, ?"
                            + " FROM savings_goals WHERE currency = ? AND currentMinor > 0",
                    new Object[]{wallet, today, now, now, currency});
            db.execSQL("UPDATE savings_goals SET fundAccountId = ? WHERE currency = ? AND currentMinor > 0", new Object[]{wallet, currency});
        }
    }

    private static long scalar(SupportSQLiteDatabase db, String sql, Object... args) {
        try (Cursor c = db.query(sql, args)) { return c.moveToFirst() ? c.getLong(0) : 0; }
    }
    private static String text(SupportSQLiteDatabase db, String sql, Object... args) {
        try (Cursor c = db.query(sql, args)) { return c.moveToFirst() ? c.getString(0) : null; }
    }
}
