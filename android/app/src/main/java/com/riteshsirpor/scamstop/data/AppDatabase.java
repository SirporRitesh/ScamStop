package com.riteshsirpor.scamstop.data;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.sqlite.db.SupportSQLiteDatabase;

@Database(entities = {SenderBlock.class, KeywordBlock.class, AllowedSender.class,
        VerdictLog.class, QuarantineEntry.class}, version = 1, exportSchema = false)
public abstract class AppDatabase extends RoomDatabase {

    /**
     * DLT entity codes of common Indian banks, so OTPs pass with no setup. A starting list,
     * not checked against the TRAI header registry.
     */
    private static final String[] DEFAULT_ALLOWED_SENDERS = {
            "HDFCBK", "SBIINB", "SBIBNK", "SBIPSG", "SBIOTP", "ATMSBI", "CBSSBI", "ICICIB",
            "ICICIT", "AXISBK", "KOTAKB", "PNBSMS", "BOBTXN", "BOBSMS", "BOIIND", "CANBNK",
            "UNIONB", "CENTBK", "IDFCFB", "IDBIBK", "INDUSB", "YESBNK", "FEDBNK", "RBLBNK",
            "PAYTMB",
    };

    /** Runs once, when the database file is first created. */
    public static final Callback SEED_ALLOWLIST = new Callback() {
        @Override
        public void onCreate(@NonNull SupportSQLiteDatabase db) {
            for (String sender : DEFAULT_ALLOWED_SENDERS) {
                db.execSQL("INSERT OR IGNORE INTO sender_allowlist (sender) VALUES (?)",
                        new Object[]{sender});
            }
        }
    };

    private static volatile AppDatabase instance;

    public abstract RuleDao ruleDao();

    public abstract VerdictLogDao verdictLogDao();

    public abstract QuarantineDao quarantineDao();

    /** Tests supply an in-memory database. Null resets. */
    @VisibleForTesting
    public static void setInstance(AppDatabase database) {
        synchronized (AppDatabase.class) {
            instance = database;
        }
    }

    public static AppDatabase get(Context context) {
        if (instance == null) {
            synchronized (AppDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(), AppDatabase.class, "scamstop.db")
                            .addCallback(SEED_ALLOWLIST)
                            .build();
                }
            }
        }
        return instance;
    }
}
