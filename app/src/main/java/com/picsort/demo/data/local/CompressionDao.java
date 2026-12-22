package com.picsort.demo.data.local;

import androidx.room.Dao;
import androidx.room.Query;
import androidx.room.Upsert;
import java.util.List;

@Dao
public interface CompressionDao {
    @Query("SELECT * FROM compression_job ORDER BY createdAt, id")
    List<CompressionRow> list();

    @Upsert
    void save(List<CompressionRow> rows);
}
