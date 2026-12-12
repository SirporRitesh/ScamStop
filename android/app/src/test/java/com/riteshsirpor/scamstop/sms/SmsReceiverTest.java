package com.riteshsirpor.scamstop.sms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.os.Looper;
import android.provider.Telephony;

import androidx.test.core.app.ApplicationProvider;

import com.riteshsirpor.scamstop.MessagePipeline;
import com.riteshsirpor.scamstop.TestDb;
import com.riteshsirpor.scamstop.data.AppDatabase;
import com.riteshsirpor.scamstop.data.Verdict;
import com.riteshsirpor.scamstop.data.VerdictLog;
import com.riteshsirpor.scamstop.ml.Thresholds;
import com.riteshsirpor.scamstop.notify.SuppressionStore;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SmsReceiverTest {

    private final List<String> classified = new ArrayList<>();
    private boolean classifierFails;
    private float[] probabilities = {0.1f, 0.1f, 0.8f}; // SAFE, PROMO, SCAM
    private Application app;
    private AppDatabase db;
    private SmsReceiver receiver;

    @Before
    public void setUp() throws Exception {
        app = ApplicationProvider.getApplicationContext();
        shadowOf(app).grantPermissions(
                Manifest.permission.RECEIVE_SMS, Manifest.permission.POST_NOTIFICATIONS);
        db = TestDb.create();
        SuppressionStore.get().clear();
        MessagePipeline.setInstance(new MessagePipeline(db, message -> {
            if (classifierFails) {
                throw new IllegalStateException("model broke");
            }
            classified.add(message);
            return probabilities;
        }, Thresholds.fromAssets(app)));
        receiver = new SmsReceiver();
        // Robolectric also registers the manifest receiver; keep only the observed one.
        shadowOf(app).clearRegisteredReceivers();
        app.registerReceiver(receiver, new IntentFilter(Telephony.Sms.Intents.SMS_RECEIVED_ACTION),
                Context.RECEIVER_EXPORTED);
    }

    @After
    public void tearDown() {
        MessagePipeline.setInstance(null);
        db.close();
    }

    /** Delivers the broadcast and waits until the receiver finishes its pending result. */
    private void deliver(Intent intent) throws Exception {
        app.sendBroadcast(intent);
        shadowOf(Looper.getMainLooper()).idle();
        BroadcastReceiver.PendingResult pending = shadowOf(receiver).getOriginalPendingResult();
        if (shadowOf(receiver).wentAsync()) {
            shadowOf(pending).getFuture().get(5, TimeUnit.SECONDS);
        }
    }

    private int notificationCount() {
        return shadowOf(app.getSystemService(NotificationManager.class))
                .getAllNotifications().size();
    }

    @Test
    public void manifestOnlyAcceptsSmsBroadcastsFromTheSystem() throws Exception {
        ActivityInfo info = app.getPackageManager().getReceiverInfo(
                new ComponentName(app, SmsReceiver.class), PackageManager.GET_META_DATA);
        assertTrue(info.exported);
        assertEquals(Manifest.permission.BROADCAST_SMS, info.permission);
    }

    @Test
    public void multipartMessageIsJoinedAndProcessedOnceAsynchronously() throws Exception {
        deliver(Pdus.smsReceived(
                Pdus.part("+919812001122", "Verify now at http://bad.exa", 7, 2, 1),
                Pdus.part("+919812001122", "mple/kyc today", 7, 2, 2)));

        assertTrue(shadowOf(receiver).wentAsync());
        assertEquals(1, classified.size());
        assertEquals("Verify now at http://bad.example/kyc today", classified.get(0));
        List<VerdictLog> logs = db.verdictLogDao().all();
        assertEquals(1, logs.size());
        assertEquals("+919812001122", logs.get(0).sender);
        assertEquals(1, db.quarantineDao().active().size());
        assertEquals(1, notificationCount());
    }

    @Test
    public void differentSendersAreNotJoined() throws Exception {
        deliver(Pdus.smsReceived(
                Pdus.single("+919812001122", "first"),
                Pdus.single("+919812003344", "second")));

        assertEquals(2, classified.size());
        assertEquals("first", classified.get(0));
        assertEquals("second", classified.get(1));
        assertEquals(2, notificationCount());
    }

    @Test
    public void pendingResultIsFinishedWhenProcessingThrows() throws Exception {
        classifierFails = true;
        deliver(Pdus.smsReceived(Pdus.single("+919812001122", "hello")));

        assertTrue(shadowOf(receiver).wentAsync());
        assertEquals(0, notificationCount());
    }

    @Test
    public void intentWithoutMessagesIsIgnored() throws Exception {
        deliver(new Intent(Telephony.Sms.Intents.SMS_RECEIVED_ACTION));
        deliver(Pdus.smsReceived());
        deliver(Pdus.smsReceived(new byte[]{1, 2}));
        receiver.onReceive(app, null);

        assertTrue(classified.isEmpty());
        assertTrue(db.verdictLogDao().all().isEmpty());
    }

    @Test
    public void nothingIsProcessedWithoutSmsPermission() throws Exception {
        shadowOf(app).denyPermissions(Manifest.permission.RECEIVE_SMS);
        deliver(Pdus.smsReceived(Pdus.single("+919812001122", "hello")));

        assertFalse(shadowOf(receiver).wentAsync());
        assertTrue(db.verdictLogDao().all().isEmpty());
    }

    private Verdict suppression(String body) {
        return SuppressionStore.get().consume("+919812001122", body);
    }

    @Test
    public void flaggedSmsArmsNotificationSuppression() throws Exception {
        deliver(Pdus.smsReceived(Pdus.single("+919812001122", "scam text")));
        assertEquals(Verdict.SCAM, suppression("scam text"));

        probabilities = new float[]{0.1f, 0.8f, 0.1f};
        deliver(Pdus.smsReceived(Pdus.single("+919812001122", "promo text")));
        assertEquals(Verdict.PROMO, suppression("promo text"));
    }

    @Test
    public void safeSmsArmsNothing() throws Exception {
        probabilities = new float[]{0.9f, 0.05f, 0.05f};
        deliver(Pdus.smsReceived(Pdus.single("+919812001122", "dinner at 8?")));

        assertNull(suppression("dinner at 8?"));
    }

    /** Hiding the messaging app's alert would then leave a scam with no alert at all. */
    @Test
    public void scamKeepsTheMessagingAlertWhenScamStopCannotWarn() throws Exception {
        shadowOf(app.getSystemService(NotificationManager.class)).setNotificationsEnabled(false);
        deliver(Pdus.smsReceived(Pdus.single("+919812001122", "scam text")));
        assertNull(suppression("scam text"));

        probabilities = new float[]{0.1f, 0.8f, 0.1f};
        deliver(Pdus.smsReceived(Pdus.single("+919812001122", "promo text")));
        assertEquals(Verdict.PROMO, suppression("promo text"));
    }
}
