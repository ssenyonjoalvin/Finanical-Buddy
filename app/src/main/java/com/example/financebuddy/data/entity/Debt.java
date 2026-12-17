package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "debts",
        foreignKeys = {@ForeignKey(entity = Budget.class, parentColumns = "id", childColumns = "budgetId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = User.class, parentColumns = "id", childColumns = "userId", onDelete = ForeignKey.SET_NULL)},
        indices = {@Index("budgetId"), @Index("userId")})
public class Debt {
    @PrimaryKey(autoGenerate = true) public long id;
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
    public Long userId;
    public Long budgetId;
    @NonNull public String creditor = "";
    @NonNull public String currency = "UGX";
    public long originalMinor;
    public long outstandingMinor;
    public int interestRateBasisPoints;
    @NonNull public String deadline = "";
    public long minimumPaymentMinor;
    @NonNull public String frequency = "MONTHLY";
    public int priority;
    @NonNull public String status = "ACTIVE";
    /** v9: full-settlement debts. Deadline, minimum payment and frequency are optional; COMPLETED only after the user confirms. */
    @NonNull @ColumnInfo(defaultValue = "") public String description = "";
    @NonNull @ColumnInfo(defaultValue = "") public String borrowedDate = "";
    /** Repayment order: 0 is cleared first. */
    @ColumnInfo(defaultValue = "0") public int position;
    public Long completedAt;
}

