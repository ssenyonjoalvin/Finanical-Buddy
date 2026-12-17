package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** A place money is kept (wallet): cash, mobile money, bank, SACCO. Referenced accounts are archived, never deleted. */
@Entity(tableName = "accounts",
        indices = {@Index(value = "clientReference", unique = true), @Index(value = {"name", "currency"}, unique = true)})
public class Account {
    public static final String CASH = "CASH", MOBILE_MONEY = "MOBILE_MONEY", BANK = "BANK", SACCO = "SACCO", OTHER = "OTHER",
            /** v9: a savings fund; does not count as free money by default. */ SAVINGS = "SAVINGS";
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String clientReference = java.util.UUID.randomUUID().toString();
    @NonNull public String name = "";
    @NonNull public String type = CASH;
    /** Free text the user chooses (e.g. MTN, Airtel, a bank name). */
    @NonNull @ColumnInfo(defaultValue = "") public String provider = "";
    @NonNull public String currency = "UGX";
    @ColumnInfo(defaultValue = "0") public long openingBalanceMinor;
    @NonNull public String openingDate = "";
    /** Counts toward "available cash" (a locked fixed deposit would not). */
    @ColumnInfo(defaultValue = "1") public boolean liquid = true;
    @NonNull @ColumnInfo(defaultValue = "ACTIVE") public String status = "ACTIVE";
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
}
