package com.riteshsirpor.scamstop;

import android.content.Context;

import androidx.annotation.VisibleForTesting;

import com.riteshsirpor.scamstop.data.Action;
import com.riteshsirpor.scamstop.data.AppDatabase;
import com.riteshsirpor.scamstop.data.QuarantineEntry;
import com.riteshsirpor.scamstop.data.Stage;
import com.riteshsirpor.scamstop.data.Verdict;
import com.riteshsirpor.scamstop.data.VerdictLog;
import com.riteshsirpor.scamstop.ml.Classifier;
import com.riteshsirpor.scamstop.ml.SmsClassifier;
import com.riteshsirpor.scamstop.ml.Thresholds;
import com.riteshsirpor.scamstop.rules.RuleEngine;
import com.riteshsirpor.scamstop.rules.RuleMatch;

import org.json.JSONException;

import java.io.IOException;
import java.util.Locale;

/**
 * The one path every message takes: rules, then the classifier, then Room. It reads and
 * writes the database, so call it off the main thread.
 */
public final class MessagePipeline {

    /** What happened to one message. */
    public static final class Result {
        public final Verdict verdict;
        public final Stage stage;
        public final String reason;
        /** Classifier probability, or "--" for rules. */
        public final String score;
        /** Rules and inference; the database write that records this value is not included. */
        public final double latencyMs;
        public final Action action;
        /** Row in quarantine, or -1 for SAFE messages. */
        public final long quarantineId;

        private Result(Verdict verdict, Stage stage, String reason, String score, double latencyMs,
                Action action, long quarantineId) {
            this.verdict = verdict;
            this.stage = stage;
            this.reason = reason;
            this.score = score;
            this.latencyMs = latencyMs;
            this.action = action;
            this.quarantineId = quarantineId;
        }
    }

    private final AppDatabase db;
    private final RuleEngine rules;
    private final Classifier classifier;
    private final Thresholds thresholds;

    public MessagePipeline(AppDatabase db, Classifier classifier, Thresholds thresholds) {
        this.db = db;
        this.rules = new RuleEngine(db.ruleDao());
        this.classifier = classifier;
        this.thresholds = thresholds;
    }

    private static MessagePipeline create(Context context) throws IOException, JSONException {
        return new MessagePipeline(AppDatabase.get(context), new SmsClassifier(context),
                Thresholds.fromAssets(context));
    }

    private static MessagePipeline instance;

    /** The process-wide pipeline, built on first use. Call it off the main thread. */
    public static synchronized MessagePipeline get(Context context)
            throws IOException, JSONException {
        if (instance == null) {
            instance = create(context.getApplicationContext());
        }
        return instance;
    }

    /** JVM tests cannot load TFLite, so they supply their own pipeline. Null resets. */
    @VisibleForTesting
    public static synchronized void setInstance(MessagePipeline pipeline) {
        instance = pipeline;
    }

    /** Synchronized because the TFLite interpreter is not thread-safe. */
    public synchronized Result process(String sender, String body) {
        long start = System.nanoTime();
        String from = sender == null ? "" : sender;
        String text = body == null ? "" : body;

        Verdict verdict;
        Stage stage;
        String reason;
        String score;
        RuleMatch match = rules.match(from, text);
        if (match != null) {
            verdict = match.verdict;
            stage = match.stage;
            reason = match.reason;
            score = match.score;
        } else {
            stage = Stage.TFLITE;
            float[] p = classifier.predict(text);
            float probability;
            if (p[SmsClassifier.SCAM] >= thresholds.scam) {
                verdict = Verdict.SCAM;
                probability = p[SmsClassifier.SCAM];
                reason = "Model: looks like a scam";
            } else if (p[SmsClassifier.PROMO] >= thresholds.promo) {
                probability = p[SmsClassifier.PROMO];
                if (RuleEngine.downgradesPromo(from, text)) {
                    verdict = Verdict.SAFE;
                    reason = "Model: promotional, allowed (-T/-S/-G sender, no link)";
                } else {
                    verdict = Verdict.PROMO;
                    reason = "Model: looks like marketing";
                }
            } else {
                verdict = Verdict.SAFE;
                probability = p[SmsClassifier.SAFE];
                reason = "Model: no scam or marketing detected";
            }
            // For a downgrade this is p(PROMO), the probability the reason refers to.
            score = String.format(Locale.ROOT, "%.2f", probability);
        }

        Action action = verdict == Verdict.SCAM ? Action.QUARANTINE_ALERT
                : verdict == Verdict.PROMO ? Action.QUARANTINE_SILENT
                : Action.ALLOW;
        double latencyMs = (System.nanoTime() - start) / 1e6;

        VerdictLog log = new VerdictLog();
        log.sender = from;
        log.body = verdict == Verdict.SAFE ? null : text;
        log.stage = stage;
        log.reason = reason;
        log.score = score;
        log.latencyMs = latencyMs;
        log.verdict = verdict;
        log.action = action;
        log.timestamp = System.currentTimeMillis();

        long quarantineId = db.runInTransaction(() -> {
            db.verdictLogDao().insert(log);
            if (log.verdict == Verdict.SAFE) {
                return -1L;
            }
            return db.quarantineDao().insert(new QuarantineEntry(log.sender, log.body,
                    log.verdict, log.reason, log.score, log.timestamp));
        });

        return new Result(verdict, stage, reason, score, latencyMs, action, quarantineId);
    }
}
