package com.riteshsirpor.scamstop.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.test.core.app.ApplicationProvider;

import com.riteshsirpor.scamstop.TestDb;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class QuarantineDaoTest {

    private AppDatabase db;
    private QuarantineDao dao;

    @Before
    public void setUp() {
        db = TestDb.create();
        dao = db.quarantineDao();
    }

    @After
    public void tearDown() {
        db.close();
    }

    private long add(String body) {
        return dao.insert(new QuarantineEntry("s", body, Verdict.SCAM, "r", "--", 1));
    }

    @Test
    public void restoreReturnsTheEntryOnceAndKeepsItsData() {
        long id = add("one");
        add("two");

        assertTrue(dao.restore(id));
        assertFalse(dao.restore(id));
        assertFalse(dao.restore(999));

        assertEquals(1, dao.active().size());
        assertEquals("two", dao.active().get(0).body);
        assertEquals("one", dao.find(id).body);
        assertTrue(dao.find(id).restored);
    }

    @Test
    public void purgeRemovesQuarantinedEntriesButKeepsRestoredOnes() {
        long restored = add("one");
        add("two");
        add("three");
        dao.restore(restored);

        assertEquals(2, dao.purge());

        assertTrue(dao.active().isEmpty());
        assertEquals("one", dao.find(restored).body);
    }

    @Test
    public void purgeErasesLoggedBodiesButKeepsTelemetry() {
        VerdictLog log = new VerdictLog();
        log.sender = "s";
        log.body = "flagged text";
        log.stage = Stage.TFLITE;
        log.reason = "r";
        log.score = "0.90";
        log.latencyMs = 1.5;
        log.verdict = Verdict.SCAM;
        log.action = Action.QUARANTINE_ALERT;
        log.timestamp = 7;
        db.verdictLogDao().insert(log);
        add("flagged text");

        dao.purge();

        VerdictLog kept = db.verdictLogDao().all().get(0);
        assertNull(kept.body);
        assertEquals("s", kept.sender);
        assertEquals("r", kept.reason);
        assertEquals("0.90", kept.score);
        assertEquals(1.5, kept.latencyMs, 0);
        assertEquals(Verdict.SCAM, kept.verdict);
        assertEquals(7, kept.timestamp);
    }

    @Test
    public void appDatabaseSeedsTheAllowlistOnFirstCreation() throws Exception {
        AppDatabase real = AppDatabase.get(ApplicationProvider.getApplicationContext());
        ExecutorService background = Executors.newSingleThreadExecutor(); // Room bans the main thread
        try {
            assertTrue(background.submit(() -> real.ruleDao().allowedSenders()).get().contains("HDFCBK"));
        } finally {
            background.shutdown();
        }
    }
}
