package com.riteshsirpor.scamstop.data;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Transaction;

import java.util.List;

@Dao
public abstract class QuarantineDao {

    @Insert
    public abstract long insert(QuarantineEntry entry);

    /** Entries still in quarantine, newest first. */
    @Query("SELECT * FROM quarantine WHERE restored = 0 ORDER BY id DESC")
    public abstract List<QuarantineEntry> active();

    /** Same rows as {@link #active()}, re-delivered whenever the table changes. */
    @Query("SELECT * FROM quarantine WHERE restored = 0 ORDER BY id DESC")
    public abstract LiveData<List<QuarantineEntry>> activeLive();

    @Query("SELECT * FROM quarantine WHERE id = :id")
    public abstract QuarantineEntry find(long id);

    /** True only for the call that actually restored the entry; a single atomic UPDATE. */
    public boolean restore(long id) {
        return markRestored(id) == 1;
    }

    @Query("UPDATE quarantine SET restored = 1 WHERE id = :id AND restored = 0")
    protected abstract int markRestored(long id);

    /**
     * Deletes everything still quarantined and erases every body kept in verdict_log; the rest
     * of each log row stays. Restored messages keep their quarantine copy. Returns the number
     * of entries deleted.
     */
    @Transaction
    public int purge() {
        eraseLoggedBodies();
        return deleteQuarantined();
    }

    @Query("UPDATE verdict_log SET body = NULL")
    protected abstract void eraseLoggedBodies();

    @Query("DELETE FROM quarantine WHERE restored = 0")
    protected abstract int deleteQuarantined();
}
