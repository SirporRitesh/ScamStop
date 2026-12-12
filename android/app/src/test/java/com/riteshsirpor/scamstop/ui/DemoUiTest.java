package com.riteshsirpor.scamstop.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.test.core.app.ApplicationProvider;

import com.riteshsirpor.scamstop.MainActivity;
import com.riteshsirpor.scamstop.MessagePipeline;
import com.riteshsirpor.scamstop.R;
import com.riteshsirpor.scamstop.TestDb;
import com.riteshsirpor.scamstop.data.AppDatabase;
import com.riteshsirpor.scamstop.data.QuarantineEntry;
import com.riteshsirpor.scamstop.data.Verdict;
import com.riteshsirpor.scamstop.data.VerdictLog;
import com.riteshsirpor.scamstop.ml.Thresholds;
import com.riteshsirpor.scamstop.notify.ScamNotificationListenerService;
import com.riteshsirpor.scamstop.notify.SuppressionStore;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;

import java.util.List;

/**
 * The UI against a real Room database and the real rules. Only the TFLite model is replaced:
 * its native library is Android-only, so a scripted classifier scores by keyword here and the
 * presets are checked against the real model in an on-device test.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class DemoUiTest {

    private Application app;
    private AppDatabase db;
    private MessagePipeline pipeline;
    private ActivityController<MainActivity> controller;
    private MainActivity activity;

    @Before
    public void setUp() throws Exception {
        app = ApplicationProvider.getApplicationContext();
        shadowOf(app).grantPermissions(Manifest.permission.RECEIVE_SMS,
                Manifest.permission.POST_NOTIFICATIONS);
        db = TestDb.create();
        SuppressionStore.get().clear();
        AppDatabase.setInstance(db);
        pipeline = new MessagePipeline(db, message -> {
            String m = message.toLowerCase();
            if (m.contains("blocked") || m.contains("kyc")) {
                return new float[]{0.05f, 0.05f, 0.9f}; // SAFE, PROMO, SCAM
            }
            if (m.contains("sale")) {
                return new float[]{0.1f, 0.8f, 0.1f};
            }
            return new float[]{0.9f, 0.05f, 0.05f};
        }, Thresholds.fromAssets(app));
        MessagePipeline.setInstance(pipeline);
        controller = Robolectric.buildActivity(MainActivity.class).setup();
        activity = controller.get();
    }

    @After
    public void tearDown() {
        controller.pause().stop().destroy();
        MessagePipeline.setInstance(null);
        AppDatabase.setInstance(null);
        db.close();
    }

    private void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private <T extends View> T view(int id) {
        return activity.findViewById(id);
    }

    private void click(int id) {
        assertTrue("clickable " + id, view(id).performClick());
        idle();
    }

    private void typeInto(int id, String text) {
        ((EditText) view(id)).setText(text);
    }

    private ViewGroup list(int id) {
        return view(id);
    }

    private String text(View v) {
        return ((TextView) v).getText().toString();
    }

    private String telemetry(int index) {
        return text(list(R.id.telemetry_list).getChildAt(index));
    }

    private void showConsole() {
        if (view(R.id.console_view).getVisibility() != View.VISIBLE) {
            click(R.id.mode_toggle);
        }
    }

    private boolean notificationText(String fragment) {
        for (Notification n : shadowOf(app.getSystemService(NotificationManager.class))
                .getAllNotifications()) {
            CharSequence big = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT);
            if (big != null && big.toString().contains(fragment)) {
                return true;
            }
        }
        return false;
    }

    // --- view toggle -------------------------------------------------------------------

    @Test
    public void startsInGuardianViewAndTogglesToConsoleAndBack() {
        assertEquals(View.VISIBLE, view(R.id.guardian_view).getVisibility());
        assertEquals(View.GONE, view(R.id.console_view).getVisibility());
        assertEquals("Developer view", text(view(R.id.mode_toggle)));

        click(R.id.mode_toggle);
        assertEquals(View.GONE, view(R.id.guardian_view).getVisibility());
        assertEquals(View.VISIBLE, view(R.id.console_view).getVisibility());
        assertEquals("Simple view", text(view(R.id.mode_toggle)));

        click(R.id.mode_toggle);
        assertEquals(View.VISIBLE, view(R.id.guardian_view).getVisibility());
        assertEquals(View.GONE, view(R.id.console_view).getVisibility());
    }

    @Test
    public void toggleKeepsTypedTextAndSurvivesRecreation() {
        showConsole();
        typeInto(R.id.sim_sender, "VM-TEST-S");
        click(R.id.mode_toggle);
        click(R.id.mode_toggle);
        assertEquals("VM-TEST-S", text(view(R.id.sim_sender)));

        controller.recreate();
        activity = controller.get();
        assertEquals(View.VISIBLE, view(R.id.console_view).getVisibility());
        assertEquals("VM-TEST-S", text(view(R.id.sim_sender)));
    }

    @Test
    public void bothViewsReadTheSameDatabase() {
        click(R.id.test_scam);
        assertEquals(1, list(R.id.guardian_list).getChildCount());
        showConsole();
        assertEquals(1, list(R.id.telemetry_list).getChildCount());
        assertTrue(telemetry(0).contains("[VERDICT: SCAM]"));
    }

    // --- Guardian View -----------------------------------------------------------------

    @Test
    public void guardianTestButtonsExplainTheResultInPlainEnglish() {
        click(R.id.test_scam);
        assertEquals("Result: This looks like a scam. Do not tap links or share your OTP.",
                text(view(R.id.test_result)));
        click(R.id.test_promo);
        assertEquals("Result: This is advertising. ScamStop set it aside quietly.",
                text(view(R.id.test_result)));
        click(R.id.test_otp);
        assertEquals("Result: No scam found. This message is allowed.",
                text(view(R.id.test_result)));
        click(R.id.test_normal);
        assertEquals("Result: No scam found. This message is allowed.",
                text(view(R.id.test_result)));

        // Only the scam and the promo are set aside.
        assertEquals(2, db.quarantineDao().active().size());
        assertEquals(2, list(R.id.guardian_list).getChildCount());
        assertEquals(View.GONE, view(R.id.guardian_empty).getVisibility());
    }

    @Test
    public void guardianListShowsPlainEnglishItemsWithRestore() {
        assertEquals(View.VISIBLE, view(R.id.guardian_empty).getVisibility());
        click(R.id.test_scam);

        View item = list(R.id.guardian_list).getChildAt(0);
        assertEquals("This looks like a scam. Do not tap links or share your OTP.",
                text(item.findViewById(R.id.item_title)));
        assertTrue(text(item.findViewById(R.id.item_from)).startsWith("From "));
        assertFalse(text(item.findViewById(R.id.item_body)).isEmpty());
        assertEquals("Restore", text(item.findViewById(R.id.item_restore)));
    }

    @Test
    public void guardianTextIsAtLeastTwentySp() {
        click(R.id.test_scam);
        float scaled = activity.getResources().getDisplayMetrics().scaledDensity;
        int[] ids = {R.id.status, R.id.test_result, R.id.test_scam, R.id.open_settings,
                R.id.purge_button, R.id.guardian_empty};
        for (int id : ids) {
            assertTrue("sp of " + activity.getResources().getResourceEntryName(id),
                    ((TextView) view(id)).getTextSize() / scaled >= 19.99f);
        }
        View item = list(R.id.guardian_list).getChildAt(0);
        for (int id : new int[]{R.id.item_title, R.id.item_from, R.id.item_body,
                R.id.item_restore}) {
            assertTrue(((TextView) item.findViewById(id)).getTextSize() / scaled >= 19.99f);
        }
    }

    @Test
    public void guardianTouchTargetsAreAtLeast48dp() {
        click(R.id.test_scam);
        float density = activity.getResources().getDisplayMetrics().density;
        List<Button> buttons = new java.util.ArrayList<>();
        for (int id : new int[]{R.id.mode_toggle, R.id.test_scam, R.id.test_promo,
                R.id.test_otp, R.id.test_normal, R.id.purge_button, R.id.open_settings,
                R.id.notif_enable}) {
            buttons.add(view(id));
        }
        buttons.add(list(R.id.guardian_list).getChildAt(0).findViewById(R.id.item_restore));
        for (Button b : buttons) {
            assertTrue(b.getMinHeight() / density >= 48f && b.getMinWidth() / density >= 48f);
        }
    }

    @Test
    public void restoreRemovesTheItemButKeepsAnAuditRow() {
        click(R.id.test_scam);
        QuarantineEntry entry = db.quarantineDao().active().get(0);

        list(R.id.guardian_list).getChildAt(0).findViewById(R.id.item_restore).performClick();
        idle();

        assertTrue(db.quarantineDao().active().isEmpty());
        assertEquals(0, list(R.id.guardian_list).getChildCount());
        assertEquals(View.VISIBLE, view(R.id.guardian_empty).getVisibility());
        assertTrue(db.quarantineDao().find(entry.id).restored);
    }

    @Test
    public void guardianPurgeAsksFirstAndCancelChangesNothing() {
        click(R.id.test_scam);
        click(R.id.purge_button);

        AlertDialog dialog = (AlertDialog) ShadowDialog.getLatestDialog();
        assertNotNull(dialog);
        dialog.getButton(DialogInterface.BUTTON_NEGATIVE).performClick();
        idle();

        assertEquals(1, db.quarantineDao().active().size());
        assertEquals(1, list(R.id.guardian_list).getChildCount());
    }

    @Test
    public void guardianPurgeConfirmedDeletesCopiesAndLoggedBodies() {
        click(R.id.test_scam);
        click(R.id.test_promo);
        click(R.id.purge_button);

        ((AlertDialog) ShadowDialog.getLatestDialog())
                .getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        idle();

        assertTrue(db.quarantineDao().active().isEmpty());
        assertEquals(0, list(R.id.guardian_list).getChildCount());
        for (VerdictLog log : db.verdictLogDao().all()) {
            assertNull(log.body);
        }
    }

    // --- Developer Console -------------------------------------------------------------

    @Test
    public void everyPresetRunsThroughThePipelineAndShowsTelemetry() {
        showConsole();
        assertEquals(View.VISIBLE, view(R.id.telemetry_empty).getVisibility());

        String[][] expected = {
                // preset id, sender, stage, verdict, score
                {"preset_kyc", "+919812001122", "TFLITE", "SCAM", "0.90"},
                {"preset_promo", "VM-SHOPIT-P", "RULE", "PROMO", "--"},
                {"preset_otp", "VM-HDFCBK-S", "RULE", "SAFE", "--"},
                // The link switches the allowlist off, so the model decides.
                {"preset_otp_link", "VM-HDFCBK-S", "TFLITE", "SCAM", "0.90"},
                {"preset_chat", "+919812007788", "TFLITE", "SAFE", "0.90"},
        };
        for (int i = 0; i < expected.length; i++) {
            String[] e = expected[i];
            int id = activity.getResources().getIdentifier(e[0], "id", app.getPackageName());
            click(id);

            String line = telemetry(0); // newest first
            assertTrue(line, line.contains("[SENDER: " + e[1] + "]"));
            assertTrue(line, line.contains("[STAGE: " + e[2] + "]"));
            assertTrue(line, line.contains("[VERDICT: " + e[3] + "]"));
            assertTrue(line, line.contains("[SCORE: " + e[4] + "]"));
            assertTrue(line, line.matches("(?s).*\\[LATENCY_MS: \\d+\\.\\d\\].*"));
            assertEquals(i + 1, list(R.id.telemetry_list).getChildCount());
        }
        assertEquals(View.GONE, view(R.id.telemetry_empty).getVisibility());
        assertEquals(5, db.verdictLogDao().all().size());
    }

    @Test
    public void presetFillsTheFieldsSoItCanBeEditedAndRerun() {
        showConsole();
        click(R.id.preset_promo);
        assertEquals("VM-SHOPIT-P", text(view(R.id.sim_sender)));
        assertFalse(text(view(R.id.sim_body)).isEmpty());
    }

    @Test
    public void customSenderAndBodyAreRun() {
        showConsole();
        typeInto(R.id.sim_sender, "+911234567890");
        typeInto(R.id.sim_body, "Your account is blocked");
        click(R.id.sim_run);

        assertTrue(telemetry(0).contains("[SENDER: +911234567890]"));
        assertTrue(telemetry(0).contains("[VERDICT: SCAM]"));
    }

    @Test
    public void simulatedScamFiresTheNotificationAndOthersDoNot() {
        showConsole();
        click(R.id.preset_chat);
        click(R.id.preset_promo);
        click(R.id.preset_otp);
        assertTrue(shadowOf(app.getSystemService(NotificationManager.class))
                .getAllNotifications().isEmpty());

        click(R.id.preset_kyc);
        assertTrue(notificationText("test message"));
    }

    @Test
    public void telemetryUpdatesLiveWhenARealMessageArrives() {
        showConsole();
        pipeline.process("+919800000000", "Your account is blocked, share OTP");
        idle();

        assertEquals(1, list(R.id.telemetry_list).getChildCount());
        assertTrue(telemetry(0).contains("[SENDER: +919800000000]"));
        assertEquals(1, list(R.id.guardian_list).getChildCount());
    }

    @Test
    public void consolePurgeIsOneTapAndEmptiesQuarantine() {
        showConsole();
        click(R.id.preset_kyc);
        assertEquals(1, db.quarantineDao().active().size());

        click(R.id.console_purge);

        assertNull(ShadowDialog.getLatestDialog());
        assertTrue(db.quarantineDao().active().isEmpty());
        assertNull(db.verdictLogDao().all().get(0).body);
    }

    // --- inline rule manager -----------------------------------------------------------

    @Test
    public void keywordRuleChangesLaterSimulatorVerdictsUntilRemoved() {
        showConsole();
        click(R.id.preset_chat);
        assertTrue(telemetry(0).contains("[VERDICT: SAFE]"));

        typeInto(R.id.block_keyword_input, "  dinner ");
        click(R.id.block_keyword_add);
        assertEquals(Arrays_asList("dinner"), db.ruleDao().blockedKeywords());
        assertEquals("", text(view(R.id.block_keyword_input)));
        assertEquals(1, list(R.id.block_keyword_list).getChildCount());

        click(R.id.preset_chat);
        assertTrue(telemetry(0), telemetry(0).contains("[STAGE: RULE]"));
        assertTrue(telemetry(0), telemetry(0).contains("[VERDICT: SCAM]"));

        list(R.id.block_keyword_list).getChildAt(0).findViewById(R.id.rule_remove)
                .performClick();
        idle();
        assertTrue(db.ruleDao().blockedKeywords().isEmpty());
        assertEquals(0, list(R.id.block_keyword_list).getChildCount());

        click(R.id.preset_chat);
        assertTrue(telemetry(0).contains("[STAGE: TFLITE]"));
        assertTrue(telemetry(0).contains("[VERDICT: SAFE]"));
    }

    @Test
    public void senderBlocklistTurnsASafeSenderIntoScam() {
        showConsole();
        typeInto(R.id.block_sender_input, "+919812007788");
        click(R.id.block_sender_add);

        click(R.id.preset_chat);
        assertTrue(telemetry(0).contains("[STAGE: RULE]"));
        assertTrue(telemetry(0).contains("[VERDICT: SCAM]"));
    }

    @Test
    public void allowlistEntryLetsALinkFreeBankMessageThroughWithoutTheModel() {
        showConsole();
        String body = "Your account will be blocked, OTP 123456";
        typeInto(R.id.sim_sender, "VM-NEWBNK-S");
        typeInto(R.id.sim_body, body);
        click(R.id.sim_run);
        assertTrue(telemetry(0).contains("[VERDICT: SCAM]"));

        typeInto(R.id.allow_sender_input, "NEWBNK");
        click(R.id.allow_sender_add);
        assertEquals(1, db.ruleDao().allowedSenders().stream()
                .filter("NEWBNK"::equals).count());
        click(R.id.sim_run);
        assertTrue(telemetry(0), telemetry(0).contains("[STAGE: RULE]"));
        assertTrue(telemetry(0), telemetry(0).contains("[VERDICT: SAFE]"));
    }

    @Test
    public void ruleListsShowSeededAllowlistAndIgnoreBlankInput() {
        showConsole();
        int seeded = db.ruleDao().allowedSenders().size();
        assertTrue(seeded > 0);
        assertEquals(seeded, list(R.id.allow_sender_list).getChildCount());

        typeInto(R.id.block_sender_input, "   ");
        click(R.id.block_sender_add);
        assertTrue(db.ruleDao().blockedSenders().isEmpty());
    }

    // --- notification access -----------------------------------------------------------

    private void grantNotificationAccess() {
        Settings.Secure.putString(app.getContentResolver(), "enabled_notification_listeners",
                new ComponentName(app, ScamNotificationListenerService.class).flattenToString());
        controller.pause().resume(); // as when returning from system settings
        idle();
    }

    @Test
    public void guardianOffersNotificationAccessOnlyUntilItIsGranted() {
        assertEquals(View.VISIBLE, view(R.id.notif_card).getVisibility());

        click(R.id.notif_enable);
        Intent started = shadowOf(activity).getNextStartedActivity();
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, started.getAction());

        grantNotificationAccess();
        assertEquals(View.GONE, view(R.id.notif_card).getVisibility());

        Settings.Secure.putString(app.getContentResolver(), "enabled_notification_listeners", null);
        controller.pause().resume();
        idle();
        assertEquals(View.VISIBLE, view(R.id.notif_card).getVisibility());
    }

    @Test
    public void consoleShowsWhetherNotificationAccessIsGranted() {
        showConsole();
        assertEquals("NOTIF_ACCESS: OFF", text(view(R.id.notif_access)));

        grantNotificationAccess();
        assertEquals("NOTIF_ACCESS: GRANTED", text(view(R.id.notif_access)));
    }

    @Test
    public void telemetryShowsSuppressedNotifications() {
        showConsole();
        SuppressionStore.get().logSuppressed(
                "com.google.android.apps.messaging", "+919812001122", Verdict.SCAM);
        idle();

        assertEquals(1, list(R.id.suppressed_list).getChildCount());
        String line = text(list(R.id.suppressed_list).getChildAt(0));
        assertTrue(line, line.contains("[SUPPRESSED]"));
        assertTrue(line, line.contains("[SUPPRESSED_PKG: com.google.android.apps.messaging]"));
        assertTrue(line, line.contains("[SENDER: +919812001122]"));
        assertTrue(line, line.contains("[VERDICT: SCAM]"));
    }

    @Test
    public void simulatorNeverArmsSuppression() {
        click(R.id.test_scam);

        assertFalse(SuppressionStore.get().wasFlagged(Presets.KYC_PHISHING.sender,
                Presets.KYC_PHISHING.body));
    }

    private static List<String> Arrays_asList(String... items) {
        return java.util.Arrays.asList(items);
    }
}
