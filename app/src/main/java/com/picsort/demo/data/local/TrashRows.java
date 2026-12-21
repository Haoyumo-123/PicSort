package com.picsort.demo.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.PrimaryKey;

public final class TrashRows {
    private TrashRows() {}

    public static class VerifiedSize {
        @NonNull public final String mediaId;
        public final Long bytes;

        public VerifiedSize(@NonNull String mediaId, Long bytes) {
            this.mediaId = mediaId;
            this.bytes = bytes;
        }
    }

    @Entity(tableName = "trash_batch")
    public static class BatchRow {
        @PrimaryKey @NonNull public final String id;
        public final long startedAt;

        public BatchRow(@NonNull String id, long startedAt) {
            this.id = id;
            this.startedAt = startedAt;
        }
    }

    @Entity(tableName = "trash_item", primaryKeys = {"batchId", "mediaId"},
            foreignKeys = @ForeignKey(entity = BatchRow.class, parentColumns = "id",
                    childColumns = "batchId", onDelete = ForeignKey.CASCADE))
    public static class ItemRow {
        @NonNull public final String batchId;
        @NonNull public final String mediaId;
        @NonNull public final String uri;
        public final Long bytes;
        @NonNull public final String status;

        public ItemRow(@NonNull String batchId, @NonNull String mediaId, @NonNull String uri,
                       Long bytes, @NonNull String status) {
            this.batchId = batchId;
            this.mediaId = mediaId;
            this.uri = uri;
            this.bytes = bytes;
            this.status = status;
        }
    }
}
