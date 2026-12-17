package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.*;

@Entity(tableName = "scenario_plans",
        foreignKeys = @ForeignKey(entity = ScenarioPlan.class, parentColumns = "id", childColumns = "baseScenarioId", onDelete = ForeignKey.RESTRICT),
        indices = @Index("baseScenarioId"))
public class ScenarioPlan {
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String name = "";
    @NonNull public String currency = "UGX";
    @NonNull public String startDate = "";
    /** Monday = bit 0, Sunday = bit 6. */
    public int weekdays = 127;
    /** Zero uses all matching dates; otherwise use the first N matching dates each month. */
    public int monthlyDays;
    /** Optional comma-separated ISO dates; when present these replace weekdays. */
    @NonNull public String customDates = "";
    /** Before v6: one fixed monthly income. The v6 migration turns it into a {@link ScenarioIncome} line; kept only for old backups. */
    public boolean hasIncome;
    public long incomeMinor;
    public static final String STANDALONE = "STANDALONE", BASE = "BASE", VARIANT = "VARIANT";
    /** STANDALONE, BASE (has variants; never changed by a what-if) or VARIANT (= base + its deltas). */
    @NonNull @ColumnInfo(defaultValue = "STANDALONE") public String kind = STANDALONE;
    public Long baseScenarioId;
    /** Money to keep aside: a balance below it counts as a shortfall in the cash-flow timeline. */
    @ColumnInfo(defaultValue = "0") public long bufferMinor;
    public boolean archived;
    public long updatedAt = System.currentTimeMillis();
    /** v9: WHAT_IF (estimates for comparing) or ROUTINE (a daily routine template). */
    public static final String WHAT_IF = "WHAT_IF", ROUTINE = "ROUTINE";
    @NonNull @ColumnInfo(defaultValue = "WHAT_IF") public String planType = WHAT_IF;
    /** v9: days a routine applies to, bit 0 = Monday ... bit 6 = Sunday; 0 = any day. */
    @ColumnInfo(defaultValue = "0") public int days;
}
