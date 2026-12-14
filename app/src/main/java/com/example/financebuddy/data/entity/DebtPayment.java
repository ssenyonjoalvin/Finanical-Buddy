package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "debt_payments",
        foreignKeys = {@ForeignKey(entity = Debt.class, parentColumns = "id", childColumns = "debtId", onDelete = ForeignKey.RESTRICT), @ForeignKey(entity = Budget.class, parentColumns = "id", childColumns = "budgetId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = Account.class, parentColumns = "id", childColumns = "accountId", onDelete = ForeignKey.RESTRICT)},
        indices = {@Index("debtId"), @Index("budgetId"), @Index(value = "clientReference", unique = true), @Index("accountId")})
public class DebtPayment {
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String clientReference = java.util.UUID.randomUUID().toString();
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
    public long debtId;
    public Long budgetId;
    public long amountMinor;
    @NonNull public String currency = "UGX";
    @NonNull public String date = "";
    @NonNull public String notes = "";
    /** Wallet the money moved through (v5). Null only for rows the repository has not yet assigned. */
    public Long accountId;
    /** Split of {@link #amountMinor} (v6): principal reduces the balance, interest is the cost. Older rows: all principal. */
    @androidx.room.ColumnInfo(defaultValue = "0") public long principalMinor;
    @androidx.room.ColumnInfo(defaultValue = "0") public long interestMinor;
}
