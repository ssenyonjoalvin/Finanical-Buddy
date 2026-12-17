package com.example.financebuddy.data;

import androidx.annotation.NonNull;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;

/**
 * Schema v8 (Phase 5): statement import. Expenses and income get a nullable, unique importKey. Records typed in
 * keep NULL, and SQLite treats every NULL as distinct, so only imported records are held unique. Nothing to backfill.
 */
public final class SchemaV8 {
    private SchemaV8() {}

    public static final Migration MIGRATION_7_8 = new Migration(7, 8) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            db.execSQL("ALTER TABLE `ledger_transactions` ADD COLUMN `importKey` TEXT");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_ledger_transactions_importKey` ON `ledger_transactions` (`importKey`)");
            db.execSQL("ALTER TABLE `income` ADD COLUMN `importKey` TEXT");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_income_importKey` ON `income` (`importKey`)");
        }
    };
}
