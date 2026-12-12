package com.riteshsirpor.scamstop.notify;

import android.os.SystemClock;

import androidx.annotation.VisibleForTesting;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.riteshsirpor.scamstop.data.Verdict;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;
import java.util.Locale;

/**
 * The SCAM and PROMO messages that just arrived, so the messaging app's own notification for
 * them can be dismissed. Held in memory only: after a process restart nothing is known, and
 * every notification is left alone.
 */
public final class SuppressionStore {

    /** One dismissed notification, for the Developer Console. No message text. */
    public static final class Event {
        public final String packageName;
        public final String sender;
        public final Verdict verdict;
        public final long timestamp = System.currentTimeMillis();

        private Event(String packageName, String sender, Verdict verdict) {
            this.packageName = packageName;
            this.sender = sender;
            this.verdict = verdict;
        }
    }

    private static final class Entry {
        final String sender;
        final String body;
        final Verdict verdict;
        final long added = SystemClock.elapsedRealtime();
        boolean used;

        Entry(String sender, String body, Verdict verdict) {
            this.sender = sender;
            this.body = body;
            this.verdict = verdict;
        }
    }

    static final long TTL_MS = 15_000;
    /** Old entries are kept to recognise earlier messages in a conversation notification. */
    private static final int HISTORY = 50;
    private static final int EVENTS = 10;

    private static final SuppressionStore INSTANCE = new SuppressionStore();

    private final LinkedList<Entry> entries = new LinkedList<>();
    private final MutableLiveData<List<Event>> events =
            new MutableLiveData<>(Collections.<Event>emptyList());
    private final List<Event> recent = new ArrayList<>();
    private Runnable onAdded;

    public static SuppressionStore get() {
        return INSTANCE;
    }

    /** SAFE messages are ignored, so they can never be suppressed. */
    public void add(String sender, String body, Verdict verdict) {
        if (verdict != Verdict.SCAM && verdict != Verdict.PROMO) {
            return;
        }
        Runnable listener;
        synchronized (this) {
            entries.add(new Entry(senderKey(sender), bodyKey(body), verdict));
            if (entries.size() > HISTORY) {
                entries.removeFirst();
            }
            listener = onAdded;
        }
        if (listener != null) {
            listener.run();
        }
    }

    /** Uses up the matching entry if there is a live one. Null means leave the notification. */
    public synchronized Verdict consume(String title, String text) {
        long now = SystemClock.elapsedRealtime();
        Entry match = null;
        for (Entry entry : entries) {
            if (!entry.used && now - entry.added <= TTL_MS && matches(entry, title, text)) {
                // Prefer the entry from this very sender over one matched on its text only.
                if (match == null || entry.sender.equals(senderKey(title))) {
                    match = entry;
                }
            }
        }
        if (match == null) {
            return null;
        }
        match.used = true;
        return match.verdict;
    }

    /** Whether this message was ever judged SCAM or PROMO, expired or used entries included. */
    public synchronized boolean wasFlagged(String title, String text) {
        for (Entry entry : entries) {
            if (matches(entry, title, text)) {
                return true;
            }
        }
        return false;
    }

    /** Main thread only, which is where notification listeners are called. */
    public synchronized void logSuppressed(String packageName, String sender, Verdict verdict) {
        recent.add(0, new Event(packageName, sender, verdict));
        if (recent.size() > EVENTS) {
            recent.remove(EVENTS);
        }
        events.setValue(new ArrayList<>(recent));
    }

    /** Newest first. */
    public LiveData<List<Event>> events() {
        return events;
    }

    /** Called after every add, on the adding thread. */
    synchronized void setOnAdded(Runnable listener) {
        onAdded = listener;
    }

    @VisibleForTesting
    public synchronized void clear() {
        entries.clear();
        recent.clear();
        onAdded = null;
        events.setValue(Collections.<Event>emptyList());
    }

    /**
     * The body must match. The title must be the sender, or else a name: messaging apps show
     * a saved contact or a business in place of the number. A different number never matches.
     */
    private static boolean matches(Entry entry, String title, String text) {
        if (title == null || text == null || !entry.body.equals(bodyKey(text))) {
            return false;
        }
        String shown = senderKey(title);
        return entry.sender.equals(shown) || (!shown.isEmpty() && !isNumber(shown));
    }

    private static boolean isNumber(String senderKey) {
        return senderKey.matches("\\d+");
    }

    /**
     * A phone number compares by its last ten digits, so "+91 98120 01122" and "098120 01122"
     * are one sender. Headers and short codes compare whole, ignoring case.
     */
    private static String senderKey(String sender) {
        if (sender == null) {
            return "";
        }
        // Messaging apps wrap numbers in invisible direction marks.
        String s = sender.replaceAll("\\p{Cf}", "").trim();
        if (s.matches("\\+?[\\d\\s()\\-]+")) {
            String digits = s.replaceAll("\\D", "");
            return digits.length() > 10 ? digits.substring(digits.length() - 10) : digits;
        }
        return s.toUpperCase(Locale.ROOT);
    }

    private static String bodyKey(String body) {
        return body == null ? "" : body.replaceAll("\\s+", " ").trim();
    }
}
