package com.picsort.demo.data.local;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.RoomDatabase;
import androidx.room.migration.Migration;
import androidx.sqlite.db.SupportSQLiteDatabase;
import com.picsort.demo.data.local.ReviewRows.EntryRow;
import com.picsort.demo.data.local.ReviewRows.MarkRow;
import com.picsort.demo.data.local.ReviewRows.SessionRow;
import com.picsort.demo.data.local.TrashRows.BatchRow;
import com.picsort.demo.data.local.TrashRows.ItemRow;

@Database(entities = {SessionRow.class, EntryRow.class, MarkRow.class, BatchRow.class, ItemRow.class, CompressionRow.class}, version = 3)
public abstract class ReviewDatabase extends RoomDatabase {
    public static final Migration MIGRATION_1_2 = new Migration(1, 2) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS trash_batch (" +
                    "id TEXT NOT NULL PRIMARY KEY, startedAt INTEGER NOT NULL)");
            database.execSQL("CREATE TABLE IF NOT EXISTS trash_item (" +
                    "batchId TEXT NOT NULL, mediaId TEXT NOT NULL, uri TEXT NOT NULL, bytes INTEGER, " +
                    "status TEXT NOT NULL, PRIMARY KEY(batchId, mediaId), " +
                    "FOREIGN KEY(batchId) REFERENCES trash_batch(id) ON UPDATE NO ACTION ON DELETE CASCADE)");
        }
    };

    public static final Migration MIGRATION_2_3 = new Migration(2, 3) {
        @Override
        public void migrate(@NonNull SupportSQLiteDatabase database) {
            database.execSQL("CREATE TABLE IF NOT EXISTS compression_job (" +
                    "id TEXT NOT NULL PRIMARY KEY, createdAt INTEGER NOT NULL, status TEXT NOT NULL, payload TEXT NOT NULL)");
        }
    };

    public abstract CompressionDao compression();
    public abstract ReviewDao review();
    public abstract TrashDao trash();
}
