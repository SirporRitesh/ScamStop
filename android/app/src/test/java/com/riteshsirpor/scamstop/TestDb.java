package com.riteshsirpor.scamstop;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.riteshsirpor.scamstop.data.AppDatabase;

/** In-memory database with the same first-run seed as the real one. */
public final class TestDb {

    public static AppDatabase create() {
        return Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .addCallback(AppDatabase.SEED_ALLOWLIST)
                // Room threads would make LiveData tests timing dependent.
                .setQueryExecutor(Runnable::run)
                .setTransactionExecutor(Runnable::run)
                .allowMainThreadQueries()
                .build();
    }
}
