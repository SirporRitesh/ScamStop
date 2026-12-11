package com.riteshsirpor.scamstop.data;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** ScamStop's own copy of a flagged message. The system inbox is not touched. */
@Entity(tableName = "quarantine")
public class QuarantineEntry {

    @PrimaryKey(autoGenerate = true)
    public long id;
    public String sender;
    public String body;
    public Verdict verdict;
    public String reason;
    public String score;
    /** Epoch milliseconds. */
    public long timestamp;
    public boolean restored;

    public QuarantineEntry(String sender, String body, Verdict verdict, String reason, String score,
            long timestamp) {
        this.sender = sender;
        this.body = body;
        this.verdict = verdict;
        this.reason = reason;
        this.score = score;
        this.timestamp = timestamp;
    }
}
