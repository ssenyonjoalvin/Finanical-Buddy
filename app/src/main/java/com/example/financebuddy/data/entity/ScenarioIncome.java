package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.*;

/**
 * An income line of one spending plan (v6). Plans own their income so a what-if can try a side business or a
 * salary change without touching real records. Best case uses max, realistic typical, worst min (0 ≤ min ≤ typical ≤ max).
 */
@Entity(tableName = "scenario_incomes",
        foreignKeys = {@ForeignKey(entity = ScenarioPlan.class, parentColumns = "id", childColumns = "scenarioId", onDelete = ForeignKey.CASCADE),
                @ForeignKey(entity = IncomeSource.class, parentColumns = "id", childColumns = "incomeSourceId", onDelete = ForeignKey.SET_NULL)},
        indices = {@Index("scenarioId"), @Index(value = "incomeKey", unique = true), @Index("incomeSourceId")})
public class ScenarioIncome {
    public static final String MONTHLY = "MONTHLY", WEEKLY = "WEEKLY", DAILY = "DAILY";
    @PrimaryKey(autoGenerate = true) public long id;
    public long scenarioId;
    /** Stable key that what-if changes refer to (never the row id). */
    @NonNull public String incomeKey = java.util.UUID.randomUUID().toString();
    @NonNull public String name = "";
    /** MONTHLY (on {@link #byMonthDay}), WEEKLY (every 7 days from the plan start) or DAILY (on the plan's days). */
    @NonNull public String frequency = MONTHLY;
    /** Pay day for MONTHLY, 1–31; clamped to the month's last day. */
    @ColumnInfo(defaultValue = "1") public int byMonthDay = 1;
    public long minMinor;
    public long typicalMinor;
    public long maxMinor;
    /** The real source this line was copied from, if any. Only a label link: plan figures never change real records. */
    public Long incomeSourceId;
    public int position;
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
}
