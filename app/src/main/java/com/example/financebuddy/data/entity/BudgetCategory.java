package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "budget_categories",
        foreignKeys = {@ForeignKey(entity = Budget.class, parentColumns = "id", childColumns = "budgetId", onDelete = ForeignKey.RESTRICT)},
        indices = {@Index("budgetId")})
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
}

