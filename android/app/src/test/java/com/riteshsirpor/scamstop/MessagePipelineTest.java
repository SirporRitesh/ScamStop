package com.riteshsirpor.scamstop;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.test.core.app.ApplicationProvider;

import com.riteshsirpor.scamstop.data.Action;
import com.riteshsirpor.scamstop.data.AppDatabase;
import com.riteshsirpor.scamstop.data.QuarantineEntry;
import com.riteshsirpor.scamstop.data.Stage;
import com.riteshsirpor.scamstop.data.Verdict;
import com.riteshsirpor.scamstop.data.VerdictLog;
import com.riteshsirpor.scamstop.ml.Thresholds;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;

/** The TFLite native library is Android-only, so Stage 2 probabilities are scripted here. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MessagePipelineTest {

    private static final String BODY = "Your parcel is waiting";

    private final List<String> classified = new ArrayList<>();
    private float[] probabilities; // SAFE, PROMO, SCAM
    private AppDatabase db;
    private MessagePipeline pipeline;

    @Before
    public void setUp() throws Exception {
        db = TestDb.create();
        pipeline = new MessagePipeline(db, message -> {
            classified.add(message);
            return probabilities;
        }, Thresholds.fromAssets(ApplicationProvider.getApplicationContext()));
        scripted(0.1f, 0.1f, 0.8f);
    }

    @After
    public void tearDown() {
        db.close();
    }

    private void scripted(float safe, float promo, float scam) {
        probabilities = new float[]{safe, promo, scam};
    }

    private VerdictLog onlyLog() {
        List<VerdictLog> logs = db.verdictLogDao().all();
        assertEquals(1, logs.size());
        return logs.get(0);
    }

    @Test
    public void ruleDecisionSkipsTheClassifier() {
        MessagePipeline.Result result = pipeline.process("VM-SHOPIT-P", "Big sale");

        assertTrue(classified.isEmpty());
        assertEquals(Stage.RULE, result.stage);
        assertEquals(Verdict.PROMO, result.verdict);
        assertEquals(Action.QUARANTINE_SILENT, result.action);
        assertEquals("--", result.score);
    }

    @Test
    public void undecidedMessageFallsToTheClassifier() {
        MessagePipeline.Result result = pipeline.process("+919812001122", BODY);

        assertEquals(1, classified.size());
        assertEquals(Stage.TFLITE, result.stage);
        assertEquals(Verdict.SCAM, result.verdict);
        assertEquals(Action.QUARANTINE_ALERT, result.action);
        assertEquals("0.80", result.score);
        assertTrue(result.latencyMs > 0);
    }

    @Test
    public void thresholdsAreInclusiveAndScamIsCheckedFirst() {
        scripted(0f, 0.5f, 0.5f);
        assertEquals(Verdict.SCAM, pipeline.process("+919812001122", BODY).verdict);
        scripted(0.5f, 0.5f, 0f);
        assertEquals(Verdict.PROMO, pipeline.process("+919812001122", BODY).verdict);
        scripted(0.4f, 0.3f, 0.3f);
        MessagePipeline.Result safe = pipeline.process("+919812001122", BODY);
        assertEquals(Verdict.SAFE, safe.verdict);
        assertEquals(Action.ALLOW, safe.action);
        assertEquals("0.40", safe.score);
    }

    @Test
    public void transactionalServiceAndGovernmentPromoWithoutLinkIsDowngraded() {
        scripted(0.1f, 0.8f, 0.1f);
        for (String sender : new String[]{"VM-SHOPIT-T", "VM-SHOPIT-S", "VM-SHOPIT-G"}) {
            MessagePipeline.Result result = pipeline.process(sender, BODY);
            assertEquals(sender, Verdict.SAFE, result.verdict);
            assertEquals(sender, Stage.TFLITE, result.stage);
        }
        assertEquals(3, classified.size());
        assertTrue(db.quarantineDao().active().isEmpty());
    }

    @Test
    public void promoWithLinkOrFromPhoneNumberIsNotDowngraded() {
        scripted(0.1f, 0.8f, 0.1f);
        assertEquals(Verdict.PROMO, pipeline.process("VM-SHOPIT-T", "Offer at shopit.in").verdict);
        assertEquals(Verdict.PROMO, pipeline.process("+919812001122", BODY).verdict);
        assertEquals(Verdict.PROMO, pipeline.process("VM-SHOPIT", BODY).verdict);
    }

    @Test
    public void scamFromTransactionalHeaderStaysScam() {
        assertEquals(Verdict.SCAM, pipeline.process("VM-SHOPIT-T", BODY).verdict);
    }

    @Test
    public void safeMessageIsLoggedWithoutItsBodyAndNotQuarantined() {
        scripted(0.9f, 0.05f, 0.05f);
        MessagePipeline.Result result = pipeline.process("+919812001122", BODY);

        VerdictLog log = onlyLog();
        assertNull(log.body);
        assertEquals("+919812001122", log.sender);
        assertEquals(Verdict.SAFE, log.verdict);
        assertEquals(Action.ALLOW, log.action);
        assertEquals(Stage.TFLITE, log.stage);
        assertEquals(result.latencyMs, log.latencyMs, 0);
        assertTrue(log.timestamp > 0);
        assertTrue(db.quarantineDao().active().isEmpty());
    }

    @Test
    public void safeRuleVerdictAlsoOmitsTheBody() {
        pipeline.process("VM-HDFCBK-S", "482913 is your OTP");
        VerdictLog log = onlyLog();
        assertNull(log.body);
        assertEquals("--", log.score);
    }

    @Test
    public void flaggedMessageIsLoggedAndQuarantined() {
        MessagePipeline.Result result = pipeline.process("+919812001122", BODY);

        VerdictLog log = onlyLog();
        assertEquals(BODY, log.body);
        QuarantineEntry entry = db.quarantineDao().active().get(0);
        assertNotNull(entry);
        assertEquals(result.quarantineId, entry.id);
        assertEquals("+919812001122", entry.sender);
        assertEquals(BODY, entry.body);
        assertEquals(Verdict.SCAM, entry.verdict);
        assertEquals(result.reason, entry.reason);
        assertEquals("0.80", entry.score);
        assertEquals(log.timestamp, entry.timestamp);
    }

    @Test
    public void missingSenderAndBodyAreHandled() {
        scripted(0.9f, 0.05f, 0.05f);
        assertEquals(Verdict.SAFE, pipeline.process(null, null).verdict);
        assertEquals("", onlyLog().sender);
    }
}
