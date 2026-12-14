package com.example.financebuddy.data.entity;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/** One change to a financial record, written in the same database transaction as the change itself. */
@Entity(tableName = "audit_log", indices = @Index({"entityTable", "entityId"}))
public class AuditEntry {
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String entityTable = "";
    public long entityId;
    /** CREATE | UPDATE | VOID | ARCHIVE | MERGE | ... */
    @NonNull public String action = "";
    @NonNull @ColumnInfo(defaultValue = "") public String beforeJson = "";
    @NonNull @ColumnInfo(defaultValue = "") public String afterJson = "";
    @NonNull @ColumnInfo(defaultValue = "") public String reason = "";
    public long createdAt = System.currentTimeMillis();
}
