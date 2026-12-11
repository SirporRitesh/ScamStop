package com.riteshsirpor.scamstop.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** A bank or OTP sender whose link-free messages are SAFE. */
@Entity(tableName = "sender_allowlist")
public class AllowedSender {

    @PrimaryKey
    @NonNull
    public final String sender;

    public AllowedSender(@NonNull String sender) {
        this.sender = sender;
    }
}
