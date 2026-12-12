package com.riteshsirpor.scamstop.notify;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Notification;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Looper;
import android.service.notification.StatusBarNotification;

import androidx.core.app.NotificationCompat;
import androidx.core.app.Person;
import androidx.test.core.app.ApplicationProvider;

import com.riteshsirpor.scamstop.data.Verdict;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ScamNotificationListenerServiceTest {

    private static final String MESSAGES = "com.google.android.apps.messaging";
    private static final String SENDER = "+919812001122";
    private static final String BODY = "Your KYC expired. Verify at http://bad.example";

    private final SuppressionStore store = SuppressionStore.get();
    private ScamNotificationListenerService service;
    private int nextId;

    @Before
    public void setUp() {
        store.clear();
        service = Robolectric.setupService(ScamNotificationListenerService.class);
    }

    private NotificationCompat.Builder builder(String title, String text) {
        return new NotificationCompat.Builder(ApplicationProvider.getApplicationContext(), "c")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(text);
    }

    /** A conversation notification the way messaging apps build them, oldest message first. */
    private Notification conversation(String title, String... texts) {
        Person from = new Person.Builder().setName(title).build();
        NotificationCompat.MessagingStyle style = new NotificationCompat.MessagingStyle(
                new Person.Builder().setName("Me").build());
        for (String text : texts) {
            style.addMessage(text, 1L, from);
        }
        return builder(title, texts[texts.length - 1]).setStyle(style).build();
    }

    private void post(String packageName, Notification notification) {
        shadowOf(service).addActiveNotification(packageName, nextId++, notification);
        StatusBarNotification[] active = service.getActiveNotifications();
        service.onNotificationPosted(active[active.length - 1]);
    }

    private int showing() {
        return service.getActiveNotifications().length;
    }

    @Test
    public void cancelsTheMessagingNotificationForAScamAndRecordsIt() {
        store.add(SENDER, BODY, Verdict.SCAM);

        post(MESSAGES, builder(SENDER, BODY).build());
        shadowOf(Looper.getMainLooper()).idle();

        assertEquals(0, showing());
        List<SuppressionStore.Event> events = store.events().getValue();
        assertEquals(1, events.size());
        assertEquals(MESSAGES, events.get(0).packageName);
        assertEquals(SENDER, events.get(0).sender);
        assertEquals(Verdict.SCAM, events.get(0).verdict);
    }

    @Test
    public void coversTheOtherCommonSmsApps() {
        for (String app : new String[]{"com.android.mms", "com.samsung.android.messaging"}) {
            store.add(SENDER, BODY, Verdict.PROMO);
            post(app, builder(SENDER, BODY).build());
            assertEquals(app, 0, showing());
        }
    }

    @Test
    public void ignoresOtherAppsEvenWithTheSameText() {
        store.add(SENDER, BODY, Verdict.SCAM);

        post("com.whatsapp", builder(SENDER, BODY).build());

        assertEquals(1, showing());
    }

    @Test
    public void leavesAnUnflaggedMessageAlone() {
        store.add(SENDER, BODY, Verdict.SCAM);

        post(MESSAGES, builder(SENDER, "123456 is your OTP").build());

        assertEquals(1, showing());
    }

    @Test
    public void neverCancelsAGroupSummaryBecauseThatDropsEveryChild() {
        store.add(SENDER, BODY, Verdict.SCAM);

        post(MESSAGES, builder(SENDER, BODY).setGroup("g").setGroupSummary(true).build());

        assertEquals(1, showing());
    }

    @Test
    public void keepsAConversationThatAlsoHoldsAnUnflaggedMessage() {
        store.add(SENDER, BODY, Verdict.SCAM);

        post(MESSAGES, conversation(SENDER, "123456 is your OTP", BODY));

        assertEquals(1, showing());
    }

    @Test
    public void cancelsAConversationMadeOnlyOfFlaggedMessages() {
        store.add(SENDER, "Big sale", Verdict.PROMO);
        post(MESSAGES, conversation(SENDER, "Big sale"));
        store.add(SENDER, BODY, Verdict.SCAM);

        post(MESSAGES, conversation(SENDER, "Big sale", BODY));

        assertEquals(0, showing());
    }

    @Test
    public void cancelsANotificationThatWasPostedBeforeTheVerdict() {
        post(MESSAGES, builder(SENDER, BODY).build());
        service.onListenerConnected();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, showing());

        store.add(SENDER, BODY, Verdict.SCAM);
        shadowOf(Looper.getMainLooper()).idle();

        assertEquals(0, showing());
    }

    @Test
    public void sweepsWhatIsAlreadyShowingWhenItConnects() {
        store.add(SENDER, BODY, Verdict.SCAM);
        shadowOf(service).addActiveNotification(MESSAGES, 1, builder(SENDER, BODY).build());

        service.onListenerConnected();
        shadowOf(Looper.getMainLooper()).idle();

        assertEquals(0, showing());
    }

    @Test
    public void cancelsWhenTheTitleIsASavedContactsName() {
        store.add(SENDER, BODY, Verdict.SCAM);

        post(MESSAGES, conversation("Mummy", BODY));

        assertEquals(0, showing());
    }

    @Test
    public void keepsAContactsOrdinaryMessage() {
        store.add(SENDER, BODY, Verdict.SCAM);

        post(MESSAGES, conversation("Mummy", "Call me when you are free"));
        post(MESSAGES, conversation("Mummy", "123456 is your OTP", BODY));

        assertEquals(2, showing());
    }

    @Test
    public void matchesTheBigTextWhenTheShortTextIsNotTheBody() {
        store.add(SENDER, BODY, Verdict.SCAM);

        post(MESSAGES, builder("Mummy", "New message")
                .setStyle(new NotificationCompat.BigTextStyle().bigText(BODY)).build());

        assertEquals(0, showing());
    }

    @Test
    public void matchesTheLatestConversationMessageWhenTheShortTextIsNotTheBody() {
        store.add(SENDER, BODY, Verdict.SCAM);
        Notification notification = conversation("Mummy", BODY);
        notification.extras.putCharSequence(Notification.EXTRA_TEXT, "New message");

        post(MESSAGES, notification);

        assertEquals(0, showing());
    }

    @Test
    public void manifestLetsOnlyTheSystemBindTheService() throws Exception {
        ServiceInfo info = ApplicationProvider.getApplicationContext().getPackageManager()
                .getServiceInfo(new ComponentName(ApplicationProvider.getApplicationContext(),
                        ScamNotificationListenerService.class), PackageManager.GET_META_DATA);
        assertTrue(info.exported);
        assertEquals("android.permission.BIND_NOTIFICATION_LISTENER_SERVICE", info.permission);
    }
}
