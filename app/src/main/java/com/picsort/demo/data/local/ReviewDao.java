package com.picsort.demo.data.local;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Upsert;
import com.picsort.demo.data.local.ReviewRows.EntryRow;
import com.picsort.demo.data.local.ReviewRows.MarkRow;
import com.picsort.demo.data.local.ReviewRows.SessionRow;
import java.util.List;

@Dao
public interface ReviewDao {
    @Query("SELECT * FROM review_session WHERE scope = :scope")
    SessionRow session(String scope);

    @Query("SELECT * FROM review_entry WHERE scope = :scope ORDER BY position")
    List<EntryRow> entries(String scope);

    @Query("SELECT * FROM pending_mark WHERE scope = :scope ORDER BY markOrder")
    List<MarkRow> marks(String scope);

    @Upsert
    void saveSession(SessionRow session);

    @Query("DELETE FROM review_session WHERE scope = :scope")
    void removeSession(String scope);

    @Query("DELETE FROM review_entry WHERE scope = :scope")
    void clearEntries(String scope);

    @Insert
    void addEntries(List<EntryRow> entries);

    @Query("UPDATE review_entry SET viewed = 1 WHERE scope = :scope AND mediaId = :mediaId")
    void markViewed(String scope, String mediaId);

    @Query("SELECT COALESCE(MAX(markOrder), 0) FROM pending_mark WHERE scope = :scope")
    long lastMarkOrder(String scope);

    @Insert
    void insertMark(MarkRow row);

    @Query("DELETE FROM pending_mark WHERE scope = :scope AND mediaId = :mediaId")
    void removeMark(String scope, String mediaId);
}
