package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** A category's limit inside one budget. */
@Entity(tableName = "budget_categories",
        foreignKeys = {@ForeignKey(entity = Budget.class, parentColumns = "id", childColumns = "budgetId", onDelete = ForeignKey.RESTRICT), @ForeignKey(entity = Category.class, parentColumns = "id", childColumns = "globalCategoryId", onDelete = ForeignKey.RESTRICT)},
        indices = {@Index("budgetId"), @Index("globalCategoryId")})
public class BudgetCategory {
    @PrimaryKey(autoGenerate = true) public long id;
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
    public long budgetId;
    @NonNull public String name = "";
    public long limitMinor;
    public int allocationPercentBasisPoints;
    @NonNull public String allocationType = "FIXED";
    @NonNull public String status = "ACTIVE";
    /** The app-wide category this limit is for (v10). Its name is copied into {@link #name}. */
    public Long globalCategoryId;
}

