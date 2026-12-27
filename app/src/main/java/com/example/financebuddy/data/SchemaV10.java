package com.example.financebuddy.data;

import android.database.Cursor;
import androidx.annotation.NonNull;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
import java.util.ArrayList;
import java.util.List;

/**
 * Schema v10: one category list for the whole app. Additive only: a new table and one empty link column on budget limits,
 * expenses and schedules, filled from the names the budgets already use. No row is removed and no amount changes.
 */
public final class SchemaV10 {
    private SchemaV10() {}

    private static final String[] LINKED = {"budget_categories", "ledger_transactions", "recurring_transactions"};

    public static final Migration MIGRATION_9_10 = new Migration(9, 10) {
        @Override public void migrate(@NonNull SupportSQLiteDatabase db) {
            // SQL copied from Room's generated schema (app/schemas/.../10.json) so migrated and fresh databases match.
            db.execSQL("CREATE TABLE IF NOT EXISTS `categories` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `name` TEXT NOT NULL, `nameKey` TEXT NOT NULL, `status` TEXT NOT NULL)");
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_nameKey` ON `categories` (`nameKey`)");
            for (String table : LINKED) {
                db.execSQL("ALTER TABLE `" + table + "` ADD COLUMN `globalCategoryId` INTEGER REFERENCES `categories`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT");
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_" + table + "_globalCategoryId` ON `" + table + "` (`globalCategoryId`)");
            }
            backfill(db);
            SchemaV5.assertForeignKeys(db);
        }
    };

    /** A brand-new database starts with the starter list. */
    static final RoomDatabase.Callback SEED = new RoomDatabase.Callback() {
        @Override public void onCreate(@NonNull SupportSQLiteDatabase db) { seed(db); }
    };

    private static void seed(SupportSQLiteDatabase db) { for (String name : Categories.STARTERS) add(db, name); }

    private static void add(SupportSQLiteDatabase db, String name) {
        long now = System.currentTimeMillis();
        db.execSQL("INSERT OR IGNORE INTO categories (createdAt, updatedAt, name, nameKey, status) VALUES (?, ?, ?, ?, 'ACTIVE')",
                new Object[]{now, now, Categories.clean(name), Categories.key(name)});
    }

    /** The starters, then every budget's own names; same-named ones become one category. Also run when an older backup is restored. */
    static void backfill(SupportSQLiteDatabase db) {
        seed(db);
        List<Object[]> lines = new ArrayList<>();
        try (Cursor c = db.query("SELECT id, name FROM budget_categories WHERE globalCategoryId IS NULL ORDER BY id")) {
            while (c.moveToNext()) lines.add(new Object[]{c.getLong(0), c.getString(1)});
        }
        for (Object[] line : lines) {
            String name = (String) line[1];
            if (Categories.key(name).isEmpty()) continue;
            add(db, name);
            db.execSQL("UPDATE budget_categories SET globalCategoryId = (SELECT id FROM categories WHERE nameKey = ?) WHERE id = ?", new Object[]{Categories.key(name), line[0]});
        }
        for (String table : new String[]{"ledger_transactions", "recurring_transactions"})
            db.execSQL("UPDATE " + table + " SET globalCategoryId = (SELECT c.globalCategoryId FROM budget_categories c WHERE c.id = " + table + ".categoryId)"
                    + " WHERE categoryId IS NOT NULL AND globalCategoryId IS NULL");
    }
}
