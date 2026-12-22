package com.picsort.demo.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "compression_job")
public class CompressionRow {
    @PrimaryKey @NonNull public final String id;
    public final long createdAt;
    @NonNull public final String status;
    @NonNull public final String payload;

    public CompressionRow(@NonNull String id, long createdAt, @NonNull String status, @NonNull String payload) {
        this.id = id;
        this.createdAt = createdAt;
        this.status = status;
        this.payload = payload;
    }
}
