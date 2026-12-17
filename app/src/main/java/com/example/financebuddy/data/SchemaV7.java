package com.example.financebuddy.data;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * Schema v7 (Phase 4.6): rolling budget periods. A budget may repeat; a period gets a row only when the user
 * changes its plan or closes it. Additive only and nothing to backfill: every existing budget stays one-off
 * (repeats = 0), so every total is unchanged.
 */
public final class SchemaV7 {
    private SchemaV7() {}

    public static final Migration MIGRATION_6_7 = new Migration(6, 7) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            createTables(db);
            db.execSQL("ALTER TABLE `budgets` ADD COLUMN `repeats` INTEGER NOT NULL DEFAULT 0");
            SchemaV5.assertForeignKeys(db);
        }
    };

    /** SQL copied from Room's generated schema (app/schemas/.../7.json) so migrated and fresh databases match. */
    static void createTables(SupportSQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `budget_periods` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `budgetId` INTEGER NOT NULL, `periodStart` TEXT NOT NULL, `periodEnd` TEXT NOT NULL, `incomeMinor` INTEGER NOT NULL, `savingsAllocationMinor` INTEGER NOT NULL, `debtAllocationMinor` INTEGER NOT NULL, `status` TEXT NOT NULL, `closedAt` INTEGER, `actualSnapshot` TEXT NOT NULL DEFAULT '', `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, FOREIGN KEY(`budgetId`) REFERENCES `budgets`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_budget_periods_budgetId_periodStart` ON `budget_periods` (`budgetId`, `periodStart`)");
        db.execSQL("CREATE TABLE IF NOT EXISTS `budget_period_categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `periodId` INTEGER NOT NULL, `categoryId` INTEGER NOT NULL, `limitMinor` INTEGER NOT NULL, FOREIGN KEY(`periodId`) REFERENCES `budget_periods`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , FOREIGN KEY(`categoryId`) REFERENCES `budget_categories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_budget_period_categories_periodId_categoryId` ON `budget_period_categories` (`periodId`, `categoryId`)");
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_budget_period_categories_categoryId` ON `budget_period_categories` (`categoryId`)");
    }
}
