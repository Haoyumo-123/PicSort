package com.picsort.demo.data.local;

import androidx.room.Database;
import androidx.room.RoomDatabase;
import com.picsort.demo.data.local.ReviewRows.EntryRow;
import com.picsort.demo.data.local.ReviewRows.MarkRow;
import com.picsort.demo.data.local.ReviewRows.SessionRow;

@Database(entities = {SessionRow.class, EntryRow.class, MarkRow.class}, version = 1)
public abstract class ReviewDatabase extends RoomDatabase {
    public abstract ReviewDao review();
}
