package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "ledger_transactions",
        foreignKeys = {@ForeignKey(entity = Budget.class, parentColumns = "id", childColumns = "budgetId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = BudgetCategory.class, parentColumns = "id", childColumns = "categoryId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = User.class, parentColumns = "id", childColumns = "userId", onDelete = ForeignKey.SET_NULL), @ForeignKey(entity = Account.class, parentColumns = "id", childColumns = "accountId", onDelete = ForeignKey.RESTRICT), @ForeignKey(entity = Category.class, parentColumns = "id", childColumns = "globalCategoryId", onDelete = ForeignKey.RESTRICT)},
        indices = {@Index("budgetId"), @Index("categoryId"), @Index("userId"), @Index(value = "clientReference", unique = true), @Index("accountId"), @Index({"currency", "date"}), @Index(value = "importKey", unique = true), @Index("globalCategoryId")})
public class LedgerTransaction {
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String clientReference = java.util.UUID.randomUUID().toString();
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
    public Long userId;
    public Long budgetId;
    /** The budget limit this counts against, if any. */
    public Long categoryId;
    /** What it was spent on, from the app-wide list (v10). Set with or without a budget. */
    public Long globalCategoryId;
    public long amountMinor;
    @NonNull public String currency = "UGX";
    @NonNull public String description = "";
    @NonNull public String date = "";
    @NonNull public String paymentMethod = "Cash";
    @NonNull public String notes = "";
    public boolean recurring;
    @NonNull public String status = "POSTED";
    /** Wallet the money moved through (v5). Null only for rows the repository has not yet assigned. */
    public Long accountId;
    /** Category name when recorded, so renaming or archiving a category never rewrites history (v5). */
    @NonNull @androidx.room.ColumnInfo(defaultValue = "") public String categoryNameSnapshot = "";
    /** Set with status VOID: the row stays for history but counts in no total (v5). */
    public Long voidedAt;
    @NonNull @androidx.room.ColumnInfo(defaultValue = "") public String voidReason = "";
    /** Set only on records imported from a statement: "walletId:line key". Unique, so a line is never imported twice (v8). */
    public String importKey;
}
