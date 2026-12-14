package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "financial_reminders",
        foreignKeys = {@ForeignKey(entity = Budget.class, parentColumns = "id", childColumns = "budgetId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = Debt.class, parentColumns = "id", childColumns = "debtId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = SavingsGoal.class, parentColumns = "id", childColumns = "goalId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = User.class, parentColumns = "id", childColumns = "userId", onDelete = ForeignKey.SET_NULL)},
        indices = {@Index("budgetId"), @Index("debtId"), @Index("goalId"), @Index("userId")})
public class FinancialReminder {
    @PrimaryKey(autoGenerate = true) public long id;
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
    public Long userId;
    public Long budgetId;
    public Long debtId;
    public Long goalId;
    @NonNull public String title = "";
    @NonNull public String type = "BILL";
    @NonNull public String dueDate = "";
    /** First date of the schedule (schema v4). Later dates are anchor + k periods, so a 31st schedule
     *  returns to the 31st after February. Empty only for rows created before v4: nextDate is used. */
    @NonNull @androidx.room.ColumnInfo(defaultValue = "") public String anchorDate = "";
    @NonNull public String frequency = "ONCE";
    public boolean enabled = true;
    @NonNull public String status = "ACTIVE";
}

