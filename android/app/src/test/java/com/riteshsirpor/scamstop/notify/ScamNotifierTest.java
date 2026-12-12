package com.riteshsirpor.scamstop.notify;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;

import androidx.test.core.app.ApplicationProvider;

import com.riteshsirpor.scamstop.MainActivity;
import com.riteshsirpor.scamstop.MessagePipeline;
import com.riteshsirpor.scamstop.TestDb;
import com.riteshsirpor.scamstop.data.AppDatabase;
import com.riteshsirpor.scamstop.ml.Thresholds;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ScamNotifierTest {

    private Application app;
    private NotificationManager manager;
    private AppDatabase db;
    private float[] probabilities = {0.1f, 0.1f, 0.8f}; // SAFE, PROMO, SCAM
    private MessagePipeline pipeline;

    @Before
    public void setUp() throws Exception {
        app = ApplicationProvider.getApplicationContext();
        manager = app.getSystemService(NotificationManager.class);
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS);
        db = TestDb.create();
        pipeline = new MessagePipeline(db, message -> probabilities, Thresholds.fromAssets(app));
    }

    @After
    public void tearDown() {
        db.close();
    }

    private void process(String body) {
        new ScamNotifier(app).onResult("+919812001122", pipeline.process("+919812001122", body));
    }

    private List<Notification> posted() {
        return shadowOf(manager).getAllNotifications();
    }

    @Test
    public void scamPostsAPlainEnglishWarningThatOpensTheApp() {
        process("Your account is blocked, share OTP");

        Notification notification = posted().get(0);
        assertEquals(ScamNotifier.CHANNEL_ID, notification.getChannelId());
        assertEquals("Scam warning",
                notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString());
        assertEquals("Do not tap links or share OTP.",
                notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString());
        String detail = notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT).toString();
        assertTrue(detail, detail.startsWith(
                "This looks like a scam. Do not tap links or share your OTP."));
        assertTrue(detail, detail.contains("+919812001122"));
        assertTrue(detail, detail.contains("still in your messaging app"));
        assertEquals(MainActivity.class.getName(), shadowOf(notification.contentIntent)
                .getSavedIntent().getComponent().getClassName());
    }

    private NotificationChannel channel() {
        return (NotificationChannel) manager.getNotificationChannel(ScamNotifier.CHANNEL_ID);
    }

    @Test
    public void channelIsLowImportanceWithoutSoundOrVibration() {
        new ScamNotifier(app);
        new ScamNotifier(app);

        assertEquals("scam_alerts_silent", ScamNotifier.CHANNEL_ID);
        assertNotNull(channel());
        assertEquals(NotificationManager.IMPORTANCE_LOW, channel().getImportance());
        assertFalse(channel().shouldVibrate());
        assertNull(channel().getSound());
    }

    /** Importance cannot be lowered on an existing channel, so the old one is removed. */
    @Test
    public void theLoudChannelFromEarlierVersionsIsDeleted() {
        manager.createNotificationChannel(new NotificationChannel(
                "scam_alerts", "Scam warnings", NotificationManager.IMPORTANCE_HIGH));

        new ScamNotifier(app);

        assertNull(manager.getNotificationChannel("scam_alerts"));
    }

    /** Before Android 8 there are no channels; the notification itself has to be quiet. */
    @Test
    @Config(sdk = 25)
    public void warningIsSilentWithoutChannels() {
        process("share OTP");

        Notification notification = posted().get(0);
        assertEquals(Notification.PRIORITY_LOW, notification.priority);
        assertEquals(0, notification.defaults);
        assertNull(notification.sound);
        assertNull(notification.vibrate);
    }

    @Test
    public void eachScamGetsItsOwnNotification() {
        process("one");
        process("two");
        assertEquals(2, posted().size());
    }

    @Test
    public void promoAndSafeNeverNotify() {
        probabilities = new float[]{0.1f, 0.8f, 0.1f};
        process("Big sale");
        probabilities = new float[]{0.9f, 0.05f, 0.05f};
        process("See you at 5");
        assertTrue(posted().isEmpty());
    }

    @Test
    public void deniedPermissionSkipsSilently() {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS);
        process("share OTP");
        assertTrue(posted().isEmpty());
        assertEquals(1, db.quarantineDao().active().size());
    }

    @Test
    public void disabledNotificationsSkipSilently() {
        shadowOf(manager).setNotificationsEnabled(false);
        process("share OTP");
        assertTrue(posted().isEmpty());
    }

    @Test
    public void simulatedScamSaysItIsATestInsteadOfClaimingAnInboxCopy() {
        new ScamNotifier(app).onResult("+919812001122",
                pipeline.process("+919812001122", "Your account is blocked, share OTP"), true);

        String detail = posted().get(0).extras
                .getCharSequence(Notification.EXTRA_BIG_TEXT).toString();
        assertTrue(detail, detail.startsWith(
                "This looks like a scam. Do not tap links or share your OTP."));
        assertTrue(detail, detail.contains("test message"));
        assertTrue(detail, !detail.contains("messaging app"));
    }
}
