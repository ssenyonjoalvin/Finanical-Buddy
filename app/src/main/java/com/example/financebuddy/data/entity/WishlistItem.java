package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** v9: something wanted but not funded. Never an expense, debt or obligation, and never part of a money total. */
@Entity(tableName = "wishlist_items",
        foreignKeys = {@ForeignKey(entity = AnnualPlan.class, parentColumns = "id", childColumns = "planId", onDelete = ForeignKey.SET_NULL),
                @ForeignKey(entity = SavingsGoal.class, parentColumns = "id", childColumns = "goalId", onDelete = ForeignKey.SET_NULL),
                @ForeignKey(entity = LedgerTransaction.class, parentColumns = "id", childColumns = "transactionId", onDelete = ForeignKey.SET_NULL)},
        indices = {@Index(value = "clientReference", unique = true), @Index("planId"), @Index("goalId"), @Index("transactionId")})
public class WishlistItem {
    public static final String WANTED = "WANTED", SAVING = "SAVING", PURCHASED = "PURCHASED", DROPPED = "DROPPED";
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String clientReference = java.util.UUID.randomUUID().toString();
    public Long planId;
    @NonNull public String name = "";
    @NonNull public String description = "";
    public long estimatedMinor;
    @NonNull public String currency = "UGX";
    public int priority;
    public int position;
    @NonNull public String addedDate = "";
    @NonNull public String status = WANTED;
    /** The goal it was promoted to ("Start saving"), and the expense that bought it. */
    public Long goalId;
    public Long transactionId;
    @NonNull public String purchasedDate = "";
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
}
