package com.example.financebuddy.data.entity;

import androidx.room.*;

/** v7: a category's limit for one budget period, when it differs from the budget's plan (or was frozen at close). */
@Entity(tableName = "budget_period_categories",
        foreignKeys = {@ForeignKey(entity = BudgetPeriod.class, parentColumns = "id", childColumns = "periodId", onDelete = ForeignKey.CASCADE),
                @ForeignKey(entity = BudgetCategory.class, parentColumns = "id", childColumns = "categoryId", onDelete = ForeignKey.CASCADE)},
        indices = {@Index(value = {"periodId", "categoryId"}, unique = true), @Index("categoryId")})
public class BudgetPeriodCategory {
    @PrimaryKey(autoGenerate = true) public long id;
    public long periodId;
    public long categoryId;
    public long limitMinor;
}
