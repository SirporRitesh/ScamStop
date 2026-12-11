package com.riteshsirpor.scamstop.ui;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.riteshsirpor.scamstop.MessagePipeline;
import com.riteshsirpor.scamstop.data.AppDatabase;
import com.riteshsirpor.scamstop.notify.ScamNotifier;

/** Sends a made-up message down the same pipeline as a real SMS. */
final class Simulator {

    interface Callback {
        /** On the main thread. */
        void onResult(MessagePipeline.Result result);

        /** On the main thread. */
        void onFailure();
    }

    private static final String TAG = "Simulator";

    private final Context context;
    private final AppDatabase db;
    private final Handler main = new Handler(Looper.getMainLooper());

    Simulator(Context context, AppDatabase db) {
        this.context = context.getApplicationContext();
        this.db = db;
    }

    /** The database and the model are used off the main thread. */
    void run(String sender, String body, Callback callback) {
        db.getQueryExecutor().execute(() -> {
            try {
                MessagePipeline.Result result =
                        MessagePipeline.get(context).process(sender, body);
                new ScamNotifier(context).onResult(sender, result, true);
                main.post(() -> callback.onResult(result));
            } catch (Exception e) {
                Log.e(TAG, "Could not run a test message", e);
                main.post(callback::onFailure);
            }
        });
    }
}
