package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.*;

@Entity(tableName = "expense_adjustment_history", foreignKeys = {
        @ForeignKey(entity = DailyScenarioSession.class, parentColumns = "id", childColumns = "sessionId", onDelete = ForeignKey.CASCADE),
        @ForeignKey(entity = DailyScenarioItem.class, parentColumns = "id", childColumns = "dailyItemId", onDelete = ForeignKey.SET_NULL)},
        indices = {@Index("sessionId"), @Index("dailyItemId")})
public class ExpenseAdjustmentHistory {
    @PrimaryKey(autoGenerate = true) public long id;
    public long sessionId;
    public Long dailyItemId;
    @NonNull public String action = "";
    @NonNull public String beforeSnapshot = "";
    @NonNull public String afterSnapshot = "";
    @NonNull public String reason = "";
    public long createdAt = System.currentTimeMillis();
}
