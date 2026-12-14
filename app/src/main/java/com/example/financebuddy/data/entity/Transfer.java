package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * Money moved between the user's own accounts. Neither income nor expense; its fee, if any, is a separate
 * expense row (feeTransactionId) written in the same database transaction.
 */
@Entity(tableName = "transfers",
        foreignKeys = {@ForeignKey(entity = Account.class, parentColumns = "id", childColumns = "fromAccountId", onDelete = ForeignKey.RESTRICT),
                @ForeignKey(entity = Account.class, parentColumns = "id", childColumns = "toAccountId", onDelete = ForeignKey.RESTRICT),
                @ForeignKey(entity = LedgerTransaction.class, parentColumns = "id", childColumns = "feeTransactionId", onDelete = ForeignKey.RESTRICT)},
        indices = {@Index(value = "clientReference", unique = true), @Index("fromAccountId"), @Index("toAccountId"),
                @Index(value = "feeTransactionId", unique = true)})
public class Transfer {
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String clientReference = java.util.UUID.randomUUID().toString();
    public long fromAccountId;
    public long toAccountId;
    public long amountMinor;
    @ColumnInfo(defaultValue = "0") public long feeMinor;
    public Long feeTransactionId;
    @NonNull public String currency = "UGX";
    @NonNull public String date = "";
    @NonNull @ColumnInfo(defaultValue = "") public String notes = "";
    @NonNull @ColumnInfo(defaultValue = "POSTED") public String status = "POSTED";
    public Long voidedAt;
    @NonNull @ColumnInfo(defaultValue = "") public String voidReason = "";
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
}
