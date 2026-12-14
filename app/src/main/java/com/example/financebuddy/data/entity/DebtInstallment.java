package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.*;

/** One scheduled installment of a debt with terms (v6). Stored so an agreed schedule never shifts. */
@Entity(tableName = "debt_installments",
        foreignKeys = @ForeignKey(entity = Debt.class, parentColumns = "id", childColumns = "debtId", onDelete = ForeignKey.CASCADE),
        indices = @Index(value = {"debtId", "number"}, unique = true))
public class DebtInstallment {
    @PrimaryKey(autoGenerate = true) public long id;
    public long debtId;
    /** 1-based. */
    public int number;
    @NonNull public String dueDate = "";
    public long principalMinor;
    public long interestMinor;
    /** Balance after this installment is paid. */
    public long balanceAfterMinor;
}
