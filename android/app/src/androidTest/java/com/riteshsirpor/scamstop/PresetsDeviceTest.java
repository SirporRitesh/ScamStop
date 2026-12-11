package com.riteshsirpor.scamstop;

import static org.junit.Assert.assertEquals;

import android.content.Context;
import android.util.Log;

import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.riteshsirpor.scamstop.data.AppDatabase;
import com.riteshsirpor.scamstop.data.Stage;
import com.riteshsirpor.scamstop.data.Verdict;
import com.riteshsirpor.scamstop.ml.SmsClassifier;
import com.riteshsirpor.scamstop.ml.Thresholds;
import com.riteshsirpor.scamstop.ui.Presets;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Arrays;

/**
 * Every demo preset, with the real TFLite model: each must end in the verdict its label
 * promises, or the demo lies. Also logs warm latency (tag ScamStopBench) for the README.
 */
@RunWith(AndroidJUnit4.class)
public class PresetsDeviceTest {

    private static final int RUNS = 50;

    @Test
    public void presetsGetTheVerdictTheirLabelPromises() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AppDatabase db = Room.inMemoryDatabaseBuilder(context, AppDatabase.class)
                .addCallback(AppDatabase.SEED_ALLOWLIST).build();
        try (SmsClassifier classifier = new SmsClassifier(context)) {
            MessagePipeline pipeline =
                    new MessagePipeline(db, classifier, Thresholds.fromAssets(context));

            check(pipeline, "KYC Phishing", Presets.KYC_PHISHING, Stage.TFLITE, Verdict.SCAM);
            check(pipeline, "DLT Promo", Presets.DLT_PROMO, Stage.RULE, Verdict.PROMO);
            check(pipeline, "Bank OTP", Presets.BANK_OTP, Stage.RULE, Verdict.SAFE);
            check(pipeline, "Bank OTP + link", Presets.BANK_OTP_PHISHING, Stage.TFLITE,
                    Verdict.SCAM);
            check(pipeline, "Normal Chat", Presets.NORMAL_CHAT, Stage.TFLITE, Verdict.SAFE);

            bench(pipeline, "RULE   (Bank OTP)", Presets.BANK_OTP);
            bench(pipeline, "TFLITE (KYC Phishing)", Presets.KYC_PHISHING);
            bench(pipeline, "TFLITE (Normal Chat)", Presets.NORMAL_CHAT);
        } finally {
            db.close();
        }
    }

    private static void check(MessagePipeline pipeline, String name, Presets.Preset preset,
            Stage stage, Verdict verdict) {
        MessagePipeline.Result r = pipeline.process(preset.sender, preset.body);
        Log.i("ScamStopBench", name + ": " + r.stage + " " + r.verdict + " score=" + r.score);
        assertEquals(name + " stage", stage, r.stage);
        assertEquals(name + " verdict", verdict, r.verdict);
    }

    private static void bench(MessagePipeline pipeline, String name, Presets.Preset preset) {
        double[] ms = new double[RUNS];
        for (int i = 0; i < RUNS; i++) {
            ms[i] = pipeline.process(preset.sender, preset.body).latencyMs;
        }
        Arrays.sort(ms);
        Log.i("ScamStopBench", String.format(java.util.Locale.ROOT,
                "latency_ms %s over %d warm runs: median=%.2f p95=%.2f max=%.2f",
                name, RUNS, ms[RUNS / 2], ms[(int) (RUNS * 0.95)], ms[RUNS - 1]));
    }
}
