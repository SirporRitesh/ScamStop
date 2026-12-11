package com.riteshsirpor.scamstop.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** A user-defined substring that marks a message as SCAM. */
@Entity(tableName = "keyword_blocklist")
public class KeywordBlock {

    @PrimaryKey
    @NonNull
    public final String keyword;

    public KeywordBlock(@NonNull String keyword) {
        this.keyword = keyword;
    }
}
