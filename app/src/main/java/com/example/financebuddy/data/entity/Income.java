package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "income",
        foreignKeys = {@ForeignKey(entity = Budget.class, parentColumns = "id", childColumns = "budgetId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = User.class, parentColumns = "id", childColumns = "userId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = Account.class, parentColumns = "id", childColumns = "accountId", onDelete = ForeignKey.RESTRICT), @ForeignKey(entity = IncomeSource.class, parentColumns = "id", childColumns = "incomeSourceId", onDelete = ForeignKey.RESTRICT)},
        indices = {@Index("budgetId"), @Index("userId"), @Index(value = "clientReference", unique = true), @Index("accountId"), @Index("incomeSourceId"), @Index({"currency", "date"}), @Index(value = "importKey", unique = true)})
public class Income {
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String clientReference = java.util.UUID.randomUUID().toString();
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
    public Long userId;
    public Long budgetId;
    public long amountMinor;
    @NonNull public String currency = "UGX";
    @NonNull public String source = "";
    @NonNull public String date = "";
    @NonNull public String frequency = "ONCE";
    @NonNull public String notes = "";
    /** Wallet the money moved through (v5). Null only for rows the repository has not yet assigned. */
    public Long accountId;
    public Long incomeSourceId;
    /** POSTED or VOID (v5). */
    @NonNull @androidx.room.ColumnInfo(defaultValue = "POSTED") public String status = "POSTED";
    public Long voidedAt;
    @NonNull @androidx.room.ColumnInfo(defaultValue = "") public String voidReason = "";
    /** Set only on records imported from a statement: "walletId:line key". Unique, so a line is never imported twice (v8). */
    public String importKey;
}
