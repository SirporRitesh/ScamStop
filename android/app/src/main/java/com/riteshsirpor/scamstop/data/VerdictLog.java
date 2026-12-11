package com.riteshsirpor.scamstop.data;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** One row per processed message. */
@Entity(tableName = "verdict_log")
public class VerdictLog {

    @PrimaryKey(autoGenerate = true)
    public long id;
    public String sender;
    /** Null for SAFE messages, and for every row once quarantine is purged. */
    public String body;
    public Stage stage;
    public String reason;
    /** Classifier probability, or "--" for rules. */
    public String score;
    @ColumnInfo(name = "latency_ms")
    public double latencyMs;
    public Verdict verdict;
    public Action action;
    /** Epoch milliseconds. */
    public long timestamp;
}
