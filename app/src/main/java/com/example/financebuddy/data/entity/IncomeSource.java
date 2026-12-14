package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** Where income comes from, with the user's own expected range (0 = not set; nothing is invented). */
@Entity(tableName = "income_sources",
        foreignKeys = @ForeignKey(entity = Account.class, parentColumns = "id", childColumns = "accountId", onDelete = ForeignKey.RESTRICT),
        indices = {@Index(value = {"name", "currency"}, unique = true), @Index("accountId")})
public class IncomeSource {
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String name = "";
    @NonNull public String currency = "UGX";
    /** SALARY | BUSINESS | CASUAL | TRANSFER_IN | OTHER */
    @NonNull @ColumnInfo(defaultValue = "OTHER") public String kind = "OTHER";
    public Long accountId;
    @ColumnInfo(defaultValue = "0") public long expectedMinMinor;
    @ColumnInfo(defaultValue = "0") public long expectedTypicalMinor;
    @ColumnInfo(defaultValue = "0") public long expectedMaxMinor;
    @NonNull @ColumnInfo(defaultValue = "ACTIVE") public String status = "ACTIVE";
    public long createdAt = System.currentTimeMillis();
    public long updatedAt = System.currentTimeMillis();
}
