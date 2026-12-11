package com.riteshsirpor.scamstop.data;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface RuleDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insert(SenderBlock rule);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insert(KeywordBlock rule);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    void insert(AllowedSender rule);

    @Delete
    void delete(SenderBlock rule);

    @Delete
    void delete(KeywordBlock rule);

    @Delete
    void delete(AllowedSender rule);

    @Query("SELECT sender FROM sender_blocklist ORDER BY sender")
    List<String> blockedSenders();

    @Query("SELECT keyword FROM keyword_blocklist ORDER BY keyword")
    List<String> blockedKeywords();

    @Query("SELECT sender FROM sender_allowlist ORDER BY sender")
    List<String> allowedSenders();
}
