package com.riteshsirpor.scamstop;

import static org.junit.Assert.assertEquals;

import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.riteshsirpor.scamstop.data.AppDatabase;
import com.riteshsirpor.scamstop.data.Stage;
import com.riteshsirpor.scamstop.data.Verdict;
import com.riteshsirpor.scamstop.ml.SmsClassifier;
import com.riteshsirpor.scamstop.ml.Thresholds;

import org.junit.Test;
import org.junit.runner.RunWith;

/** Both stages with the real TFLite model and Android's SQLite. */
@RunWith(AndroidJUnit4.class)
public class MessagePipelineDeviceTest {

    @Test
    public void rulesAndModelRunEndToEnd() throws Exception {
        android.content.Context context =
                InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .addCallback(AppDatabase.SEED_ALLOWLIST)
                .build();
        try (SmsClassifier classifier = new SmsClassifier(context)) {
            MessagePipeline pipeline =
                    new MessagePipeline(db, classifier, Thresholds.fromAssets(context));

            MessagePipeline.Result otp =
                    pipeline.process("VM-HDFCBK-S", "482913 is your OTP. Do not share it.");
            assertEquals(Stage.RULE, otp.stage);
            assertEquals(Verdict.SAFE, otp.verdict);

            MessagePipeline.Result scam = pipeline.process("+919812001122",
                    "Dear customer your SBI account will be blocked today. "
                            + "Update KYC at http://sbi-kyc.xyz/v");
            assertEquals(Stage.TFLITE, scam.stage);
            assertEquals(Verdict.SCAM, scam.verdict);

            assertEquals(2, db.verdictLogDao().all().size());
            assertEquals(1, db.quarantineDao().active().size());
        } finally {
            db.close();
        }
    }
}
