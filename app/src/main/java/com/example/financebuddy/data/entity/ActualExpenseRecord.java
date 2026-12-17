package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.*;

@Entity(tableName = "actual_expense_records", foreignKeys = {
        @ForeignKey(entity = DailyScenarioItem.class, parentColumns = "id", childColumns = "dailyItemId", onDelete = ForeignKey.CASCADE),
        @ForeignKey(entity = LedgerTransaction.class, parentColumns = "id", childColumns = "transactionId", onDelete = ForeignKey.RESTRICT)},
        indices = {@Index(value = "dailyItemId", unique = true), @Index(value = "transactionId", unique = true)})
public class ActualExpenseRecord {
    @PrimaryKey(autoGenerate = true) public long id;
    public long dailyItemId;
    public Long transactionId;
    public boolean ownsTransaction;
    @NonNull public String status = "PENDING";
    public long actualMinor;
    @NonNull public String explanation = "";
    @NonNull public String customOutcome = "";
    public boolean alternativeTransport;
    public int version;
    /** v9: the wallet it was actually paid from (null = the default wallet). */
    public Long accountId;
}
