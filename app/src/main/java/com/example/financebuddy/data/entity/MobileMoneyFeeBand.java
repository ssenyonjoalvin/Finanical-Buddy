package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** A fee the user entered for a provider's amount band. The app ships no tariffs: they change and differ by provider. */
@Entity(tableName = "mobile_money_fee_bands",
        indices = {@Index(value = {"provider", "operation", "currency", "minAmountMinor", "effectiveFrom"}, unique = true)})
public class MobileMoneyFeeBand {
    public static final String SEND = "SEND", WITHDRAW = "WITHDRAW", PAY = "PAY";
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String provider = "";
    @NonNull public String operation = SEND;
    @NonNull public String currency = "UGX";
    /** Inclusive band limits. */
    public long minAmountMinor;
    public long maxAmountMinor;
    public long feeMinor;
    @NonNull public String effectiveFrom = "";
    public long createdAt = System.currentTimeMillis();
}
