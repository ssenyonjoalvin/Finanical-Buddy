package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.*;

/** The ledger remains the source of actual amounts; the estimate is frozen at confirmation. */
@Entity(tableName = "scenario_actuals", foreignKeys = {
        @ForeignKey(entity = ScenarioItem.class, parentColumns = "id", childColumns = "itemId", onDelete = ForeignKey.CASCADE),
        @ForeignKey(entity = LedgerTransaction.class, parentColumns = "id", childColumns = "transactionId", onDelete = ForeignKey.CASCADE)},
        indices = {@Index("itemId"), @Index(value = "transactionId", unique = true)})
public class ScenarioActual {
    @PrimaryKey(autoGenerate = true) public long id;
    public long itemId;
    public long transactionId;
    public long estimatedMinor;
    @NonNull public String estimateType = "REALISTIC";
    @NonNull public String category = "";
    @NonNull public String itemName = "";
}
