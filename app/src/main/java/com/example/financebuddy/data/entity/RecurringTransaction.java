package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "recurring_transactions",
        foreignKeys = {@ForeignKey(entity = Budget.class, parentColumns = "id", childColumns = "budgetId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = BudgetCategory.class, parentColumns = "id", childColumns = "categoryId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = User.class, parentColumns = "id", childColumns = "userId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = Account.class, parentColumns = "id", childColumns = "accountId", onDelete = ForeignKey.RESTRICT), @ForeignKey(entity = Category.class, parentColumns = "id", childColumns = "globalCategoryId", onDelete = ForeignKey.RESTRICT)},
        indices = {@Index("budgetId"), @Index("categoryId"), @Index("userId"), @Index("accountId"), @Index("globalCategoryId")})
public class RecurringTransaction {
    @PrimaryKey(autoGenerate = true) public long id;
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
    public Long userId;
    public Long budgetId;
    /** The budget limit this counts against, if any. */
    public Long categoryId;
    /** What it was spent on, from the app-wide list (v10). Set with or without a budget. */
    public Long globalCategoryId;
    @NonNull public String name = "";
    @NonNull public String type = "EXPENSE";
    public long amountMinor;
    @NonNull public String currency = "UGX";
    @NonNull public String frequency = "MONTHLY";
    @NonNull public String nextDate = "";
    /** First date of the schedule (schema v4). Later dates are anchor + k periods, so a 31st schedule
     *  returns to the 31st after February. Empty only for rows created before v4: nextDate is used. */
    @NonNull @androidx.room.ColumnInfo(defaultValue = "") public String anchorDate = "";
    public boolean enabled = true;
    @NonNull public String status = "ACTIVE";
    /** Wallet the money moved through (v5). Null only for rows the repository has not yet assigned. */
    public Long accountId;
}
