package com.riteshsirpor.scamstop.notify;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.riteshsirpor.scamstop.MainActivity;
import com.riteshsirpor.scamstop.MessagePipeline;
import com.riteshsirpor.scamstop.R;
import com.riteshsirpor.scamstop.data.Verdict;

/**
 * Warns about SCAM messages with a silent banner in the notification shade. PROMO and SAFE
 * never notify.
 */
public final class ScamNotifier {

    public static final String CHANNEL_ID = "scam_alerts_silent";
    /** The loud channel of earlier versions. Android cannot lower an existing channel. */
    private static final String OLD_CHANNEL_ID = "scam_alerts";

    private final Context context;

    public ScamNotifier(Context context) {
        this.context = context.getApplicationContext();
        createChannel();
    }

    /** Here and not in an activity: an SMS can start the process with no screen open. */
    private void createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        // Does nothing if the channel exists, so the user's own settings are kept.
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                context.getString(R.string.channel_name), NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(context.getString(R.string.channel_description));
        channel.setSound(null, null);
        channel.enableVibration(false);
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(channel);
        manager.deleteNotificationChannel(OLD_CHANNEL_ID);
    }

    public void onResult(String sender, MessagePipeline.Result result) {
        onResult(sender, result, false);
    }

    /** {@code simulated} messages exist only in ScamStop, so the text must not say otherwise. */
    public void onResult(String sender, MessagePipeline.Result result, boolean simulated) {
        if (result.verdict != Verdict.SCAM) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        NotificationManagerCompat manager = NotificationManagerCompat.from(context);
        if (!manager.areNotificationsEnabled()) {
            return;
        }
        // The quarantine row is unique per alert, so alerts never replace each other.
        int id = (int) result.quarantineId;
        PendingIntent open = PendingIntent.getActivity(context, 0,
                new Intent(context, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String warning = context.getString(R.string.scam_warning);
        manager.notify(id, new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_warning)
                .setContentTitle(context.getString(R.string.scam_title))
                .setContentText(context.getString(R.string.scam_short))
                // The body is left out: it may hold the link we are warning about.
                .setStyle(new NotificationCompat.BigTextStyle().bigText(
                        context.getString(
                                simulated ? R.string.scam_detail_test : R.string.scam_detail,
                                warning, sender)))
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build());
    }
}
