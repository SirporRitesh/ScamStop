package com.riteshsirpor.scamstop.sms;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.provider.Telephony;
import android.telephony.SmsMessage;
import android.util.Log;

import androidx.core.content.ContextCompat;

import com.riteshsirpor.scamstop.MessagePipeline;
import com.riteshsirpor.scamstop.notify.ScamNotifier;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runs each incoming SMS through the pipeline, also when the app is closed. It only reads
 * the broadcast: the original still reaches the system inbox.
 */
public class SmsReceiver extends BroadcastReceiver {

    private static final String TAG = "SmsReceiver";
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null
                || !Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())
                || ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        Map<String, String> messages = messagesBySender(intent);
        if (messages.isEmpty()) {
            return;
        }
        Context app = context.getApplicationContext();
        PendingResult pending = goAsync();
        EXECUTOR.execute(() -> {
            try {
                process(app, messages);
            } finally {
                pending.finish();
            }
        });
    }

    /** One body per sender: the parts of a long SMS are joined, so a split link stays whole. */
    private static Map<String, String> messagesBySender(Intent intent) {
        Map<String, String> messages = new LinkedHashMap<>();
        try {
            SmsMessage[] parts = Telephony.Sms.Intents.getMessagesFromIntent(intent);
            if (parts == null) {
                return messages;
            }
            for (SmsMessage part : parts) {
                if (part == null || part.getMessageBody() == null) {
                    continue;
                }
                String sender = part.getOriginatingAddress();
                if (sender == null) {
                    sender = "";
                }
                String soFar = messages.get(sender);
                messages.put(sender,
                        soFar == null ? part.getMessageBody() : soFar + part.getMessageBody());
            }
        } catch (RuntimeException e) {
            // A malformed PDU must not crash the app.
            Log.w(TAG, "Could not read SMS broadcast", e);
        }
        return messages;
    }

    private static void process(Context context, Map<String, String> messages) {
        // Message text is never logged.
        try {
            MessagePipeline pipeline = MessagePipeline.get(context);
            ScamNotifier notifier = new ScamNotifier(context);
            for (Map.Entry<String, String> message : messages.entrySet()) {
                notifier.onResult(message.getKey(),
                        pipeline.process(message.getKey(), message.getValue()));
            }
        } catch (Exception e) {
            Log.e(TAG, "Could not check an incoming SMS", e);
        }
    }
}
