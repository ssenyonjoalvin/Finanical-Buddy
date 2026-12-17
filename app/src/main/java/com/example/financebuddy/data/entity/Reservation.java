package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * v9: money earmarked for a purpose while it stays in its wallet ("200,000 of the bank is for land").
 * Never changes a wallet balance; it splits a balance into reserved and free. amountMinor &gt; 0 reserves,
 * &lt; 0 releases. A goal's saved amount is the sum of its active reservations.
 */
@Entity(tableName = "reservations",
        foreignKeys = {@ForeignKey(entity = Account.class, parentColumns = "id", childColumns = "accountId", onDelete = ForeignKey.RESTRICT),
                @ForeignKey(entity = SavingsGoal.class, parentColumns = "id", childColumns = "goalId", onDelete = ForeignKey.RESTRICT),
                @ForeignKey(entity = Debt.class, parentColumns = "id", childColumns = "debtId", onDelete = ForeignKey.RESTRICT),
                @ForeignKey(entity = Income.class, parentColumns = "id", childColumns = "incomeId", onDelete = ForeignKey.SET_NULL),
                @ForeignKey(entity = LedgerTransaction.class, parentColumns = "id", childColumns = "spentTransactionId", onDelete = ForeignKey.SET_NULL),
                @ForeignKey(entity = DebtPayment.class, parentColumns = "id", childColumns = "spentPaymentId", onDelete = ForeignKey.SET_NULL)},
        indices = {@Index(value = "clientReference", unique = true), @Index("accountId"), @Index("goalId"), @Index("debtId"),
                @Index("incomeId"), @Index("spentTransactionId"), @Index("spentPaymentId")})
public class Reservation {
    public static final String GOAL = "GOAL", DEBT = "DEBT", BILL = "BILL", OTHER = "OTHER";
    public static final String ACTIVE = "ACTIVE", VOID = "VOID";
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String clientReference = java.util.UUID.randomUUID().toString();
    public long accountId;
    @NonNull public String currency = "UGX";
    public long amountMinor;
    @NonNull public String date = "";
    @NonNull public String purpose = OTHER;
    public Long goalId;
    public Long debtId;
    /** The user's words for the purpose ("Transport", "Rent"); for a goal, its name at the time. */
    @NonNull public String label = "";
    @NonNull public String notes = "";
    /** The income that prompted it, and what it was later used for. */
    public Long incomeId;
    public Long spentTransactionId;
    public Long spentPaymentId;
    @NonNull public String status = ACTIVE;
    @NonNull public String voidReason = "";
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
}
