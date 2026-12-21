package com.picsort.demo.data.local;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;
import com.picsort.demo.data.local.TrashRows.BatchRow;
import com.picsort.demo.data.local.TrashRows.ItemRow;
import java.util.List;

@Dao
public interface TrashDao {
    @Insert
    void insertBatch(BatchRow batch);

    @Insert
    void insertItems(List<ItemRow> items);

    @Update
    void updateItems(List<ItemRow> items);

    @Query("SELECT * FROM trash_batch ORDER BY startedAt DESC LIMIT 1")
    BatchRow latestBatch();

    @Query("SELECT * FROM trash_item WHERE batchId = :batchId")
    List<ItemRow> items(String batchId);

    @Query("SELECT DISTINCT mediaId FROM trash_item WHERE status = 'VERIFIED'")
    List<String> verifiedIds();

    @Query("DELETE FROM trash_batch")
    void clearHistory();

    @Query("UPDATE trash_item SET status = 'INTERRUPTED' WHERE status = 'WAITING'")
    void interruptWaitingItems();
}
