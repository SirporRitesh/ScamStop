package com.riteshsirpor.scamstop.ui;

import android.app.Activity;
import android.graphics.Color;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LiveData;

import com.riteshsirpor.scamstop.R;
import com.riteshsirpor.scamstop.data.AllowedSender;
import com.riteshsirpor.scamstop.data.AppDatabase;
import com.riteshsirpor.scamstop.data.KeywordBlock;
import com.riteshsirpor.scamstop.data.SenderBlock;
import com.riteshsirpor.scamstop.data.Verdict;
import com.riteshsirpor.scamstop.data.VerdictLog;
import com.riteshsirpor.scamstop.MessagePipeline;
import com.riteshsirpor.scamstop.notify.SuppressionStore;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Live telemetry, a simulator and the rule lists, for demos to a technical audience. */
public final class ConsolePanel {

    private static final int TELEMETRY_ROWS = 30;

    private final Activity activity;
    private final AppDatabase db;
    private final Simulator simulator;
    private final EditText senderInput;
    private final EditText bodyInput;

    public ConsolePanel(Activity activity, AppDatabase db) {
        this.activity = activity;
        this.db = db;
        this.simulator = new Simulator(activity, db);
        senderInput = activity.findViewById(R.id.sim_sender);
        bodyInput = activity.findViewById(R.id.sim_body);

        activity.findViewById(R.id.sim_run).setOnClickListener(v -> runFields());
        preset(R.id.preset_kyc, Presets.KYC_PHISHING);
        preset(R.id.preset_promo, Presets.DLT_PROMO);
        preset(R.id.preset_otp, Presets.BANK_OTP);
        preset(R.id.preset_otp_link, Presets.BANK_OTP_PHISHING);
        preset(R.id.preset_chat, Presets.NORMAL_CHAT);
        activity.findViewById(R.id.console_purge).setOnClickListener(v ->
                db.getQueryExecutor().execute(() -> db.quarantineDao().purge()));

        LifecycleOwner owner = (LifecycleOwner) activity;
        db.verdictLogDao().recentLive(TELEMETRY_ROWS).observe(owner, this::showTelemetry);
        SuppressionStore.get().events().observe(owner, this::showSuppressed);

        ruleGroup(R.id.block_sender_input, R.id.block_sender_add, R.id.block_sender_list,
                db.ruleDao().blockedSendersLive(),
                value -> db.ruleDao().insert(new SenderBlock(value)),
                value -> db.ruleDao().delete(new SenderBlock(value)));
        ruleGroup(R.id.block_keyword_input, R.id.block_keyword_add, R.id.block_keyword_list,
                db.ruleDao().blockedKeywordsLive(),
                value -> db.ruleDao().insert(new KeywordBlock(value)),
                value -> db.ruleDao().delete(new KeywordBlock(value)));
        ruleGroup(R.id.allow_sender_input, R.id.allow_sender_add, R.id.allow_sender_list,
                db.ruleDao().allowedSendersLive(),
                value -> db.ruleDao().insert(new AllowedSender(value)),
                value -> db.ruleDao().delete(new AllowedSender(value)));
    }

    private void preset(int buttonId, Presets.Preset preset) {
        activity.findViewById(buttonId).setOnClickListener(v -> {
            senderInput.setText(preset.sender);
            bodyInput.setText(preset.body);
            runFields();
        });
    }

    private void runFields() {
        String body = bodyInput.getText().toString();
        if (body.trim().isEmpty()) {
            return;
        }
        // Results show up in the telemetry feed, like those of real messages.
        simulator.run(senderInput.getText().toString().trim(), body, new Simulator.Callback() {
            @Override
            public void onResult(MessagePipeline.Result result) {
            }

            @Override
            public void onFailure() {
            }
        });
    }

    private void showTelemetry(List<VerdictLog> logs) {
        ViewGroup list = activity.findViewById(R.id.telemetry_list);
        list.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(activity);
        for (VerdictLog log : logs) {
            TextView row = (TextView) inflater.inflate(R.layout.item_telemetry, list, false);
            row.setText(format(log));
            row.setBackgroundResource(log.verdict == Verdict.SCAM ? R.drawable.border_red
                    : log.verdict == Verdict.PROMO ? R.drawable.border_amber
                    : R.drawable.border_green);
            list.addView(row);
        }
        activity.findViewById(R.id.telemetry_empty)
                .setVisibility(logs.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void showSuppressed(List<SuppressionStore.Event> events) {
        ViewGroup list = activity.findViewById(R.id.suppressed_list);
        list.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(activity);
        for (SuppressionStore.Event event : events) {
            TextView row = (TextView) inflater.inflate(R.layout.item_telemetry, list, false);
            row.setText("[SUPPRESSED]  " + time(event.timestamp) + "\n"
                    + "[SUPPRESSED_PKG: " + event.packageName + "]\n"
                    + "[SENDER: " + event.sender + "] [VERDICT: " + event.verdict + "]");
            row.setBackgroundResource(event.verdict == Verdict.SCAM
                    ? R.drawable.border_red : R.drawable.border_amber);
            list.addView(row);
        }
    }

    private static String time(long timestamp) {
        return new SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(new Date(timestamp));
    }

    private CharSequence format(VerdictLog log) {
        String head = "[VERDICT: " + log.verdict + "]";
        String text = head + "  " + time(log.timestamp) + "\n"
                + "[SENDER: " + log.sender + "]\n"
                + "[STAGE: " + log.stage + "] [SCORE: " + log.score + "] [LATENCY_MS: "
                + String.format(Locale.ROOT, "%.1f", log.latencyMs) + "]\n"
                + log.reason;
        SpannableString styled = new SpannableString(text);
        int color = ContextCompat.getColor(activity, log.verdict == Verdict.SCAM ? R.color.c_red
                : log.verdict == Verdict.PROMO ? R.color.c_amber : R.color.c_bright);
        styled.setSpan(new ForegroundColorSpan(color), 0, head.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return styled;
    }

    private interface Change {
        void apply(String value);
    }

    private void ruleGroup(int inputId, int addId, int listId, LiveData<List<String>> entries,
            Change add, Change remove) {
        EditText input = activity.findViewById(inputId);
        activity.findViewById(addId).setOnClickListener(v -> {
            String value = input.getText().toString().trim();
            if (!value.isEmpty()) {
                input.setText("");
                db.getQueryExecutor().execute(() -> add.apply(value));
            }
        });
        ViewGroup list = activity.findViewById(listId);
        entries.observe((LifecycleOwner) activity, values -> {
            list.removeAllViews();
            LayoutInflater inflater = LayoutInflater.from(activity);
            for (String value : values) {
                View row = inflater.inflate(R.layout.item_rule, list, false);
                ((TextView) row.findViewById(R.id.rule_text)).setText(value);
                row.findViewById(R.id.rule_remove).setOnClickListener(v ->
                        db.getQueryExecutor().execute(() -> remove.apply(value)));
                list.addView(row);
            }
        });
    }
}
