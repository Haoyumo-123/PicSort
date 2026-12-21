package com.picsort.demo.data.local;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

public final class ReviewRows {
    private ReviewRows() {}

    @Entity(tableName = "review_session")
    public static class SessionRow {
        @PrimaryKey @NonNull public final String scope;
        @NonNull public final String label;
        @NonNull public final String filter;
        @NonNull public final String sort;
        public final String album;
        public final String currentId;

        public SessionRow(@NonNull String scope, @NonNull String label, @NonNull String filter,
                          @NonNull String sort, String album, String currentId) {
            this.scope = scope;
            this.label = label;
            this.filter = filter;
            this.sort = sort;
            this.album = album;
            this.currentId = currentId;
        }
    }

    @Entity(tableName = "review_entry", primaryKeys = {"scope", "mediaId"},
            foreignKeys = @ForeignKey(entity = SessionRow.class, parentColumns = "scope",
                    childColumns = "scope", onDelete = ForeignKey.CASCADE),
            indices = @Index(value = {"scope", "position"}, unique = true))
    public static class EntryRow {
        @NonNull public final String scope;
        @NonNull public final String mediaId;
        public final int position;
        public final boolean viewed;

        public EntryRow(@NonNull String scope, @NonNull String mediaId, int position, boolean viewed) {
            this.scope = scope;
            this.mediaId = mediaId;
            this.position = position;
            this.viewed = viewed;
        }
    }

    @Entity(tableName = "pending_mark", primaryKeys = {"scope", "mediaId"},
            indices = @Index(value = {"scope", "markOrder"}, unique = true))
    public static class MarkRow {
        @NonNull public final String scope;
        @NonNull public final String mediaId;
        public final long markOrder;

        public MarkRow(@NonNull String scope, @NonNull String mediaId, long markOrder) {
            this.scope = scope;
            this.mediaId = mediaId;
            this.markOrder = markOrder;
        }
    }
}
