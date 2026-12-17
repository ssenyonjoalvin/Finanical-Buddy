package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "budgets",
        foreignKeys = {@ForeignKey(entity = User.class, parentColumns = "id", childColumns = "userId", onDelete = ForeignKey.SET_NULL),
                @ForeignKey(entity = ScenarioPlan.class, parentColumns = "id", childColumns = "sourceScenarioId", onDelete = ForeignKey.SET_NULL),
                @ForeignKey(entity = ScenarioRevision.class, parentColumns = "id", childColumns = "sourceRevisionId", onDelete = ForeignKey.SET_NULL)},
        indices = {@Index("userId"), @Index("sourceScenarioId"), @Index("sourceRevisionId")})
public class Budget {
    @PrimaryKey(autoGenerate = true) public long id;
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
    public Long userId;
    @NonNull public String name = "";
    @NonNull public String description = "";
    @NonNull public String period = "MONTHLY";
    @NonNull public String currency = "UGX";
    @NonNull public String startDate = "";
    @NonNull public String endDate = "";
    @NonNull public String status = "ACTIVE";
    /** v6: the plan, plan version and case (BEST, REALISTIC, WORST) this budget was created from, for forecast vs actual. */
    public Long sourceScenarioId;
    public Long sourceRevisionId;
    @NonNull @androidx.room.ColumnInfo(defaultValue = "") public String sourceCase = "";
    /**
     * v7: repeats every period of its {@link #period} kind (CUSTOM: every (end − start + 1) days) from
     * startDate, which with endDate is then the first period. Each period uses this plan unless a BudgetPeriod
     * row changes it.
     */
    @androidx.room.ColumnInfo(defaultValue = "0") public boolean repeats;
    public long incomeMinor;
    public long savingsAllocationMinor;
    public long debtAllocationMinor;
}

