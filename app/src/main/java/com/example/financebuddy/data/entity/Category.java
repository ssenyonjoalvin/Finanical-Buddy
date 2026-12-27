package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * v10: a spending category, kept once for the whole app. A {@link BudgetCategory} is this category's limit inside one budget.
 * Archived categories are no longer offered, but past records keep them.
 */
@Entity(tableName = "categories", indices = {@Index(value = "nameKey", unique = true)})
public class Category {
    public static final String ACTIVE = "ACTIVE", ARCHIVED = "ARCHIVED";
    @PrimaryKey(autoGenerate = true) public long id;
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
    @NonNull public String name = "";
    /** The name in lower case with single spaces: "Food" and " food" are the same category. */
    @NonNull public String nameKey = "";
    @NonNull public String status = ACTIVE;
}
