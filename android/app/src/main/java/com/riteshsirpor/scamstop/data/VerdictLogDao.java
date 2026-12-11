package com.riteshsirpor.scamstop.data;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import java.util.List;

@Dao
public interface VerdictLogDao {

    @Insert
    long insert(VerdictLog log);

    /** Newest first. */
    @Query("SELECT * FROM verdict_log ORDER BY id DESC")
    List<VerdictLog> all();
}
