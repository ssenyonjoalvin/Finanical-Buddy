package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.*;

/**
 * v7: one period of a repeating budget whose plan the user changed or which they closed. Periods without a row
 * use the budget's own plan. A CLOSED period keeps its plan and its actual spending frozen.
 */
@Entity(tableName = "budget_periods",
        foreignKeys = @ForeignKey(entity = Budget.class, parentColumns = "id", childColumns = "budgetId", onDelete = ForeignKey.CASCADE),
        indices = @Index(value = {"budgetId", "periodStart"}, unique = true))
public class BudgetPeriod {
    public static final String OPEN = "OPEN", CLOSED = "CLOSED";
    @PrimaryKey(autoGenerate = true) public long id;
    public long budgetId;
    @NonNull public String periodStart = "";
    @NonNull public String periodEnd = "";
    public long incomeMinor;
    public long savingsAllocationMinor;
    public long debtAllocationMinor;
    @NonNull public String status = OPEN;
    public Long closedAt;
    /** At close: {"spent": total, "categories": {"<categoryId>": spent}} in minor units. */
    @NonNull @ColumnInfo(defaultValue = "") public String actualSnapshot = "";
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
}
