package com.riteshsirpor.scamstop.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** A phone number or DLT entity code whose messages are always SCAM. */
@Entity(tableName = "sender_blocklist")
public class SenderBlock {

    @PrimaryKey
    @NonNull
    public final String sender;

    public SenderBlock(@NonNull String sender) {
        this.sender = sender;
    }
}
