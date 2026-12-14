package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "ledger_transactions",
        foreignKeys = {@ForeignKey(entity = Budget.class, parentColumns = "id", childColumns = "budgetId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = BudgetCategory.class, parentColumns = "id", childColumns = "categoryId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = User.class, parentColumns = "id", childColumns = "userId", onDelete = ForeignKey.SET_NULL)},
        indices = {@Index("budgetId"), @Index("categoryId"), @Index("userId"), @Index(value = "clientReference", unique = true)})
public class LedgerTransaction {
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String clientReference = java.util.UUID.randomUUID().toString();
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
    public Long userId;
    public Long budgetId;
    public Long categoryId;
    public long amountMinor;
    @NonNull public String currency = "UGX";
    @NonNull public String description = "";
    @NonNull public String date = "";
    @NonNull public String paymentMethod = "Cash";
    @NonNull public String notes = "";
    public boolean recurring;
    @NonNull public String status = "POSTED";
}

