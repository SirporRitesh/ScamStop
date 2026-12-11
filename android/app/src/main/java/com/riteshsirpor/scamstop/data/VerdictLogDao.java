package com.riteshsirpor.scamstop.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

@Dao
public interface VerdictLogDao {

    @Insert
    long insert(VerdictLog log);

    /** The newest rows, newest first, re-delivered whenever the log changes. */
    @Query("SELECT * FROM verdict_log ORDER BY id DESC LIMIT :limit")
    LiveData<List<VerdictLog>> recentLive(int limit);

    /** Newest first. */
    @Query("SELECT * FROM verdict_log ORDER BY id DESC")
    List<VerdictLog> all();
}
