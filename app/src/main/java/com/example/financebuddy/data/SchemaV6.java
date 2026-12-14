package com.example.financebuddy.data;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * Schema v6 (Phase 3, simulation): plan income lines with min/typical/max, base/variant plans with saved what-if
 * changes, loan terms with a stored installment schedule, principal/interest split of repayments, and the link from
 * a budget back to the plan it came from.
 *
 * Additive only. The backfill keeps every result identical: a plan's single monthly income becomes one monthly
 * income line with min = typical = max, and every earlier repayment counts fully as principal. It is shared with
 * backup restore, so an older backup ends up exactly like a migrated database.
 */
public final class SchemaV6 {
    private SchemaV6() {}

    public static final Migration MIGRATION_5_6 = new Migration(5, 6) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            createTables(db);
            addColumns(db);
            backfill(db);
            SchemaV5.assertForeignKeys(db);
        }
    };

    /** SQL copied from Room's generated schema (app/schemas/.../6.json) so migrated and fresh databases match. */
    static void createTables(SupportSQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `scenario_incomes` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `scenarioId` INTEGER NOT NULL, `incomeKey` TEXT NOT NULL, `name` TEXT NOT NULL, `frequency` TEXT NOT NULL, `byMonthDay` INTEGER NOT NULL DEFAULT 1, `minMinor` INTEGER NOT NULL, `typicalMinor` INTEGER NOT NULL, `maxMinor` INTEGER NOT NULL, `incomeSourceId` INTEGER, `position` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`scenarioId`) REFERENCES `scenario_plans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`incomeSourceId`) REFERENCES `income_sources`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scenario_incomes_scenarioId` ON `scenario_incomes` (`scenarioId`)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_scenario_incomes_incomeKey` ON `scenario_incomes` (`incomeKey`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scenario_incomes_incomeSourceId` ON `scenario_incomes` (`incomeSourceId`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `scenario_deltas` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `scenarioId` INTEGER NOT NULL, `position` INTEGER NOT NULL, `type` TEXT NOT NULL, `targetKey` TEXT NOT NULL, `payloadJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, FOREIGN KEY(`scenarioId`) REFERENCES `scenario_plans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_scenario_deltas_scenarioId_position` ON `scenario_deltas` (`scenarioId`, `position`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `debt_terms` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `debtId` INTEGER NOT NULL, `method` TEXT NOT NULL, `rateBasisPoints` INTEGER NOT NULL, `termCount` INTEGER NOT NULL, `frequency` TEXT NOT NULL, `firstDueDate` TEXT NOT NULL, `financeFeeMinor` INTEGER NOT NULL, `upfrontFeeMinor` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`debtId`) REFERENCES `debts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_debt_terms_debtId` ON `debt_terms` (`debtId`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `debt_installments` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `debtId` INTEGER NOT NULL, `number` INTEGER NOT NULL, `dueDate` TEXT NOT NULL, `principalMinor` INTEGER NOT NULL, `interestMinor` INTEGER NOT NULL, `balanceAfterMinor` INTEGER NOT NULL, FOREIGN KEY(`debtId`) REFERENCES `debts`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_debt_installments_debtId_number` ON `debt_installments` (`debtId`, `number`)");
    }

    static void addColumns(SupportSQLiteDatabase db) {
        db.execSQL("ALTER TABLE `scenario_plans` ADD COLUMN `kind` TEXT NOT NULL DEFAULT 'STANDALONE'");
        db.execSQL("ALTER TABLE `scenario_plans` ADD COLUMN `baseScenarioId` INTEGER REFERENCES `scenario_plans`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT");
        db.execSQL("ALTER TABLE `scenario_plans` ADD COLUMN `bufferMinor` INTEGER NOT NULL DEFAULT 0");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_scenario_plans_baseScenarioId` ON `scenario_plans` (`baseScenarioId`)");
        db.execSQL("ALTER TABLE `budgets` ADD COLUMN `sourceScenarioId` INTEGER REFERENCES `scenario_plans`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL");
        db.execSQL("ALTER TABLE `budgets` ADD COLUMN `sourceRevisionId` INTEGER REFERENCES `scenario_revisions`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL");
        db.execSQL("ALTER TABLE `budgets` ADD COLUMN `sourceCase` TEXT NOT NULL DEFAULT ''");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_sourceScenarioId` ON `budgets` (`sourceScenarioId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_budgets_sourceRevisionId` ON `budgets` (`sourceRevisionId`)");
        db.execSQL("ALTER TABLE `debt_payments` ADD COLUMN `principalMinor` INTEGER NOT NULL DEFAULT 0");
        db.execSQL("ALTER TABLE `debt_payments` ADD COLUMN `interestMinor` INTEGER NOT NULL DEFAULT 0");
    }

    /** Idempotent: touches only rows that have not been converted yet. */
    static void backfill(SupportSQLiteDatabase db) {
        // Before v6 a repayment reduced the balance by its full amount: it was all principal.
        db.execSQL("UPDATE debt_payments SET principalMinor = amountMinor WHERE principalMinor = 0 AND interestMinor = 0");
        // A plan's single expected monthly income becomes its first income line.
        db.execSQL("INSERT INTO scenario_incomes (scenarioId, incomeKey, name, frequency, byMonthDay, minMinor, typicalMinor, maxMinor, incomeSourceId, position, createdAt, updatedAt) "
                + "SELECT p.id, lower(hex(randomblob(16))), 'Expected income', 'MONTHLY', 1, p.incomeMinor, p.incomeMinor, p.incomeMinor, NULL, 0, "
                + "CAST(strftime('%s','now') AS INTEGER) * 1000, CAST(strftime('%s','now') AS INTEGER) * 1000 "
                + "FROM scenario_plans p WHERE p.hasIncome = 1 AND p.incomeMinor > 0 "
                + "AND NOT EXISTS (SELECT 1 FROM scenario_incomes i WHERE i.scenarioId = p.id)");
        // One source of truth from now on: the old fields are cleared once converted, so a later restore cannot re-create a deleted line.
        db.execSQL("UPDATE scenario_plans SET hasIncome = 0, incomeMinor = 0 WHERE hasIncome = 1 OR incomeMinor <> 0");
    }
}
