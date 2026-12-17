package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "savings_goals",
        foreignKeys = {@ForeignKey(entity = Budget.class, parentColumns = "id", childColumns = "budgetId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = User.class, parentColumns = "id", childColumns = "userId", onDelete = ForeignKey.SET_NULL)},
        indices = {@Index("budgetId"), @Index("userId")})
public class SavingsGoal {
    @PrimaryKey(autoGenerate = true) public long id;
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
    public Long userId;
    public Long budgetId;
    @NonNull public String name = "";
    @NonNull public String currency = "UGX";
    public long targetMinor;
    public long currentMinor;
    @NonNull public String targetDate = "";
    public int priority;
    public long monthlyContributionMinor;
    @NonNull public String status = "ACTIVE";
    /** v9. Status: NOT_STARTED, ACTIVE, PAUSED or COMPLETED, set by the user (reaching the target only offers "completed"). */
    @NonNull @ColumnInfo(defaultValue = "") public String description = "";
    @NonNull @ColumnInfo(defaultValue = "") public String notes = "";
    /** The user's ranking: 0 is the top goal. */
    @ColumnInfo(defaultValue = "0") public int position;
    public Long planId;
    /** The savings wallet this goal's money is usually kept in. */
    public Long fundAccountId;
}

