package com.riteshsirpor.scamstop.ui;

import android.app.Activity;
import android.os.Build;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.LifecycleOwner;

import com.riteshsirpor.scamstop.MessagePipeline;
import com.riteshsirpor.scamstop.R;
import com.riteshsirpor.scamstop.data.AppDatabase;
import com.riteshsirpor.scamstop.data.QuarantineEntry;
import com.riteshsirpor.scamstop.data.Verdict;

import java.util.List;

/** Large type, plain English, no setup: the default screen. */
public final class GuardianPanel {

    private final Activity activity;
    private final AppDatabase db;
    private final Simulator simulator;
    private final ViewGroup list;
    private final View empty;
    private final TextView testResult;

    public GuardianPanel(Activity activity, AppDatabase db) {
        this.activity = activity;
        this.db = db;
        this.simulator = new Simulator(activity, db);
        list = activity.findViewById(R.id.guardian_list);
        empty = activity.findViewById(R.id.guardian_empty);
        testResult = activity.findViewById(R.id.test_result);

        test(R.id.test_scam, Presets.KYC_PHISHING);
        test(R.id.test_promo, Presets.DLT_PROMO);
        test(R.id.test_otp, Presets.BANK_OTP);
        test(R.id.test_normal, Presets.NORMAL_CHAT);
        activity.findViewById(R.id.purge_button).setOnClickListener(v -> confirmPurge());

        db.quarantineDao().activeLive().observe((LifecycleOwner) activity, this::showMessages);
    }

    /** The card at the top: what protection is doing right now. */
    public void showStatus(boolean smsAllowed, boolean notificationsAllowed) {
        int title = !smsAllowed ? R.string.status_title_off
                : !notificationsAllowed ? R.string.status_title_quiet
                : R.string.status_title_on;
        int body = !smsAllowed ? R.string.status_no_sms
                : !notificationsAllowed ? R.string.status_no_notifications
                : R.string.status_ready;
        ((TextView) activity.findViewById(R.id.status_title)).setText(title);
        ((TextView) activity.findViewById(R.id.status)).setText(body);
        activity.findViewById(R.id.status_card).setBackgroundResource(
                !smsAllowed ? R.drawable.card_scam
                        : !notificationsAllowed ? R.drawable.card_warn
                        : R.drawable.card_ok);
        // Sideloaded apps can have SMS permission held back on Android 13 and later.
        activity.findViewById(R.id.status_hint).setVisibility(
                !smsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                        ? View.VISIBLE : View.GONE);
        activity.findViewById(R.id.open_settings).setVisibility(
                smsAllowed && notificationsAllowed ? View.GONE : View.VISIBLE);
    }

    private void test(int buttonId, Presets.Preset preset) {
        activity.findViewById(buttonId).setOnClickListener(v ->
                simulator.run(preset.sender, preset.body, new Simulator.Callback() {
                    @Override
                    public void onResult(MessagePipeline.Result result) {
                        testResult.setText(result.verdict == Verdict.SCAM ? R.string.result_scam
                                : result.verdict == Verdict.PROMO ? R.string.result_promo
                                : R.string.result_safe);
                        testResult.setVisibility(View.VISIBLE);
                    }

                    @Override
                    public void onFailure() {
                        testResult.setText(R.string.result_failed);
                        testResult.setVisibility(View.VISIBLE);
                    }
                }));
    }

    private void showMessages(List<QuarantineEntry> entries) {
        list.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(activity);
        for (QuarantineEntry entry : entries) {
            View item = inflater.inflate(R.layout.item_quarantine, list, false);
            boolean scam = entry.verdict == Verdict.SCAM;
            item.setBackgroundResource(scam ? R.drawable.card_scam : R.drawable.card_warn);
            ((TextView) item.findViewById(R.id.item_title))
                    .setText(scam ? R.string.item_scam_title : R.string.item_promo_title);
            ((TextView) item.findViewById(R.id.item_from))
                    .setText(activity.getString(R.string.item_from, entry.sender));
            // Plain text on purpose: a link in a scam must not be tappable here.
            ((TextView) item.findViewById(R.id.item_body)).setText(entry.body);
            Button restore = item.findViewById(R.id.item_restore);
            restore.setOnClickListener(v -> restore(entry.id));
            list.addView(item);
        }
        empty.setVisibility(entries.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void restore(long id) {
        db.getQueryExecutor().execute(() -> {
            db.quarantineDao().restore(id);
            activity.runOnUiThread(() -> Toast.makeText(
                    activity, R.string.restored_toast, Toast.LENGTH_LONG).show());
        });
    }

    private void confirmPurge() {
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(R.string.purge_title)
                .setMessage(R.string.purge_message)
                .setPositiveButton(R.string.purge_confirm, (d, which) -> purge())
                .setNegativeButton(R.string.purge_cancel, null)
                .show();
        // The dialog's default type is small; keep it as readable as the rest of the screen.
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) {
            message.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        }
        for (int which : new int[]{AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE}) {
            Button b = dialog.getButton(which);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
            b.setMinHeight(
                    (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 56,
                            activity.getResources().getDisplayMetrics()));
        }
    }

    private void purge() {
        db.getQueryExecutor().execute(() -> {
            db.quarantineDao().purge();
            activity.runOnUiThread(() -> Toast.makeText(
                    activity, R.string.purged_toast, Toast.LENGTH_LONG).show());
        });
    }
}
