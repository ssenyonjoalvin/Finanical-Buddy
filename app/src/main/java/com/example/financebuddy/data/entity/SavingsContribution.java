package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "savings_contributions",
        foreignKeys = {@ForeignKey(entity = SavingsGoal.class, parentColumns = "id", childColumns = "goalId", onDelete = ForeignKey.RESTRICT), @ForeignKey(entity = Budget.class, parentColumns = "id", childColumns = "budgetId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = Account.class, parentColumns = "id", childColumns = "accountId", onDelete = ForeignKey.RESTRICT)},
        indices = {@Index("goalId"), @Index("budgetId"), @Index(value = "clientReference", unique = true), @Index("accountId")})
public class SavingsContribution {
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String clientReference = java.util.UUID.randomUUID().toString();
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
    public long goalId;
    public Long budgetId;
    /** Positive contribution; negative withdrawal. */
    public long amountMinor;
    @NonNull public String currency = "UGX";
    @NonNull public String date = "";
    @NonNull public String notes = "";
    /** Wallet the money moved through (v5). Null only for rows the repository has not yet assigned. */
    public Long accountId;
}
