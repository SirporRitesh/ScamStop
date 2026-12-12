package com.riteshsirpor.scamstop.notify;

import android.app.Notification;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import androidx.core.app.NotificationCompat;

import com.riteshsirpor.scamstop.data.Verdict;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Optional: dismisses the messaging app's notification for an SMS ScamStop judged SCAM or
 * PROMO. It only hides the notification; the message itself is not touched. Android starts it
 * only after the user turns on notification access.
 */
public class ScamNotificationListenerService extends NotificationListenerService {

    private static final String TAG = "NotifSuppressor";
    private static final Set<String> SMS_APPS = new HashSet<>(Arrays.asList(
            "com.google.android.apps.messaging",
            "com.android.mms",
            "com.samsung.android.messaging"));

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable sweep = this::sweep;
    private boolean connected;

    /** The SMS may be judged after the messaging app has already posted its notification. */
    @Override
    public void onListenerConnected() {
        connected = true;
        SuppressionStore.get().setOnAdded(() -> main.post(sweep));
        sweep();
    }

    @Override
    public void onListenerDisconnected() {
        connected = false;
        SuppressionStore.get().setOnAdded(null);
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || !SMS_APPS.contains(sbn.getPackageName())) {
            return; // Other apps' notifications are never read.
        }
        Notification notification = sbn.getNotification();
        // Cancelling a group summary would take every notification in the group with it.
        if ((notification.flags & Notification.FLAG_GROUP_SUMMARY) != 0) {
            return;
        }
        Bundle extras = notification.extras;
        String title = string(extras.getCharSequence(Notification.EXTRA_TITLE));
        List<NotificationCompat.MessagingStyle.Message> messages = messages(notification);
        if (holdsUnflaggedMessage(messages, title)) {
            return;
        }
        // Apps differ in which of these carries the whole message.
        List<CharSequence> texts = new ArrayList<>();
        texts.add(extras.getCharSequence(Notification.EXTRA_TEXT));
        texts.add(extras.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if (!messages.isEmpty()) {
            texts.add(messages.get(messages.size() - 1).getText());
        }
        SuppressionStore store = SuppressionStore.get();
        for (CharSequence text : texts) {
            Verdict verdict = store.consume(title, string(text));
            if (verdict != null) {
                cancelNotification(sbn.getKey());
                store.logSuppressed(sbn.getPackageName(), title, verdict);
                return;
            }
        }
    }

    /** The conversation in the notification, or empty if it is not one. */
    private static List<NotificationCompat.MessagingStyle.Message> messages(
            Notification notification) {
        NotificationCompat.MessagingStyle style =
                NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(
                        notification);
        return style == null
                ? Collections.<NotificationCompat.MessagingStyle.Message>emptyList()
                : style.getMessages();
    }

    /** A conversation notification can also carry an unread OTP, which must stay visible. */
    private static boolean holdsUnflaggedMessage(
            List<NotificationCompat.MessagingStyle.Message> messages, String title) {
        for (NotificationCompat.MessagingStyle.Message message : messages) {
            if (!SuppressionStore.get().wasFlagged(title, string(message.getText()))) {
                return true;
            }
        }
        return false;
    }

    private void sweep() {
        if (!connected) {
            return;
        }
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active == null) {
                return;
            }
            for (StatusBarNotification sbn : active) {
                onNotificationPosted(sbn);
            }
        } catch (RuntimeException e) {
            // Thrown if Android unbound the service meanwhile; nothing to dismiss then.
            Log.w(TAG, "Could not read active notifications", e);
        }
    }

    private static String string(CharSequence value) {
        return value == null ? null : value.toString();
    }
}
