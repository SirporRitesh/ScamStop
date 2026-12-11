package com.riteshsirpor.scamstop.data;

import androidx.lifecycle.LiveData;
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
    LiveData<List<String>> blockedSendersLive();

    @Query("SELECT keyword FROM keyword_blocklist ORDER BY keyword")
    LiveData<List<String>> blockedKeywordsLive();

    @Query("SELECT sender FROM sender_allowlist ORDER BY sender")
    LiveData<List<String>> allowedSendersLive();

    @Query("SELECT sender FROM sender_blocklist ORDER BY sender")
    List<String> blockedSenders();

    @Query("SELECT keyword FROM keyword_blocklist ORDER BY keyword")
    List<String> blockedKeywords();

    @Query("SELECT sender FROM sender_allowlist ORDER BY sender")
    List<String> allowedSenders();
}
