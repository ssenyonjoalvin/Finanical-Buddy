package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.*;

/** Loan terms of a debt (v6). The installment schedule generated from them is stored in {@link DebtInstallment}. */
@Entity(tableName = "debt_terms",
        foreignKeys = @ForeignKey(entity = Debt.class, parentColumns = "id", childColumns = "debtId", onDelete = ForeignKey.CASCADE),
        indices = @Index(value = "debtId", unique = true))
public class DebtTerms {
    /** REDUCING: bank-style, interest on the balance left, level installments. FLAT: SACCO-style "3 % per month flat",
     *  the same interest on the original amount every period. FIXED_FEE: mobile-money style, one repayment of amount + fee. */
    public static final String REDUCING = "REDUCING", FLAT = "FLAT", FIXED_FEE = "FIXED_FEE";
    @PrimaryKey(autoGenerate = true) public long id;
    public long debtId;
    @NonNull public String method = REDUCING;
    /** Basis points (24 % = 2400): per YEAR for REDUCING, per INSTALLMENT for FLAT, unused for FIXED_FEE. */
    public int rateBasisPoints;
    /** Number of installments (always 1 for FIXED_FEE). */
    public int termCount;
    /** MONTHLY or WEEKLY. */
    @NonNull public String frequency = "MONTHLY";
    @NonNull public String firstDueDate = "";
    /** FIXED_FEE only: the total finance charge. */
    public long financeFeeMinor;
    /** Paid once at the start (processing fee, insurance); part of the effective cost, not of the installments. */
    public long upfrontFeeMinor;
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
}
