# ScamStop

An on-device SMS scam and promo detector for Android. It is a **live technical-interview
demo and a sideloaded personal tool, not a Play Store product.** Everything runs on the
phone: no backend, no account, no analytics, no internet permission.

Every message gets exactly one verdict:

| Verdict | Meaning | What ScamStop does |
|---|---|---|
| `SCAM` | Deception for money or credentials | Copies it to quarantine and shows a silent warning in the notification shade |
| `PROMO` | Unwanted but not deceptive marketing | Copies it to quarantine silently (no alert) |
| `SAFE` | Everything else | Allows it; logged without the message body |

## How it works

One pipeline, two entry points. A real SMS and a Simulator tap take the same path.

```
  incoming SMS                      Simulator / "Test Protection" buttons
  (SmsReceiver, goAsync)                       (ui/Simulator)
          \                                       /
           +------------> MessagePipeline <------+
                               |
        Stage 1: rules (deterministic, stored in Room, first match wins)
          1. sender blocklist ............................ -> SCAM
          2. keyword blocklist (user-defined) ............ -> SCAM
          3. bank/OTP allowlist (sender match, no URL,
             never for a -P header) ...................... -> SAFE
          4. DLT header suffix -P ........................ -> PROMO
                               | no rule decided
        Stage 2: TFLite 3-class classifier (TF-IDF vocabulary in Java)
          SCAM if p(SCAM) >= 0.5, else PROMO if p(PROMO) >= 0.5, else SAFE
          (-T/-S/-G senders: a PROMO result with no URL is downgraded to SAFE)
                               |
        Room: verdict_log (stage, reason, score, latency, action)
              quarantine  (sender, body, reason, score) for SCAM and PROMO
                               |
        ScamNotifier: a silent notification, for SCAM only
```

Design choices worth knowing:

- **A trusted sender is not a free pass.** The allowlist never covers a message that
  contains a link, and never covers a `-P` (promotional) header, so a phishing link sent
  under a bank's header goes to the classifier. `Bank OTP + Phishing Link` in the
  Simulator shows this.
- **Rules before the model.** Stage 1 is cheap and explainable; the model only sees what
  no rule decided. Every verdict records which stage decided and why.
- **The model is small and bundled.** 3,000-term TF-IDF vocabulary, 377 KB TFLite model.
  The vectorizer is re-implemented in Java and checked against Python on shared fixtures
  (`VectorizerParityTest`), because a mismatch would silently change predictions.

## Optional: hide the messaging app's alert for spam

A real scam or promo normally produces two alerts: your messaging app's and ScamStop's (promo:
the messaging app's only). ScamStop's scam warning is silent: no sound, vibration or
pop-up banner. If you turn on **notification access**, ScamStop dismisses the
messaging app's notification for `SCAM` and `PROMO` messages. It is off by default and the
app works without it.

- A `NotificationListenerService` looks only at notifications from Google Messages
  (`com.google.android.apps.messaging`), AOSP MMS (`com.android.mms`) and Samsung Messages
  (`com.samsung.android.messaging`). It reads nothing from other apps' notifications, although
  Android's notification access would allow it to.
- A notification is dismissed only if its text matches the body of a real SMS judged `SCAM`
  or `PROMO` in the last 15 seconds. Its title must be that sender or a name (a saved contact
  or business, such as "Mummy"); a different phone number never matches. Simulator messages
  never count.
- `SAFE` messages are left alone, including a conversation notification that holds an unread
  `SAFE` message next to a spam one. Group summaries are never cancelled.
- If ScamStop's own warnings are blocked, the messaging app's alert for a **scam** is kept,
  so a scam never ends up with no alert at all. Turning off only the "Scam warnings" channel
  is not detected.
- The match list lives in memory. The Developer Console shows `NOTIF_ACCESS: GRANTED | OFF`
  and a `[SUPPRESSED]` line (with `[SUPPRESSED_PKG: ...]`) for each dismissal; those lines
  disappear when Android ends the app's process.

It hides the notification only. The message stays in your inbox, unread, and the messaging
app may already have buzzed or shown a heads-up banner before ScamStop dismisses it.

### Turning it on

Tap **Enable notification access** in Guardian View and switch ScamStop on.

**Restricted settings (Android 13 and later, including 14+).** For an app installed outside
the Play Store by opening the APK, Android can grey this switch out and say it is a
restricted setting. Go to **Settings > Apps > ScamStop**, tap the three-dot menu, choose
**Allow restricted settings**, then turn notification access on. If the menu item is not
there, try the switch once first. This describes Android's behaviour; it has not been tried
on a physical phone here.

### What was checked

On the API 36 emulator with Google Messages: the alerts for a scam and a promo were
dismissed, the alerts for ordinary messages stayed, and a scam that was the only message
left just ScamStop's warning in the shade. A scam from a number saved as a contact was
dismissed too. Samsung Messages and AOSP MMS are covered by unit
tests only.

## Two views, one database

A button in the header switches between them. Both read the same Room data live, so a real
SMS shows up in both at once.

- **Guardian View (default)** for non-technical users: large type (20sp and up, scales with
  the system font), large touch targets, plain English, a protection status card, four
  **Test Protection** buttons, and the messages ScamStop set aside with **Restore** and
  **Purge Quarantine** (with a confirmation).
- **Developer Console** for demos: live telemetry for every message
  (`[VERDICT]`, `[SENDER]`, `[STAGE: RULE|TFLITE]`, `[SCORE]`, `[LATENCY_MS]`, and the
  reason), a Simulator with five presets and free-form input, and an inline rule manager
  for the three rule tables. JetBrains Mono, bundled.

## Measured numbers

All figures below were produced by code in this repo. Nothing is estimated.

**Model quality** (`ml/METRICS.md`, generated by `ml/train.py`; thresholds 0.5 / 0.5):

| Held-out set | Class | Precision | Recall | Support |
|---|---|---|---|---|
| Public-data test split (812 messages) | SCAM | 0.862 | 0.758 | 33 |
| | PROMO | 0.817 | 0.870 | 77 |
| | SAFE | 0.986 | 0.984 | 702 |
| Indian bank/UPI samples (30 messages) | SCAM | 1.000 | 1.000 | 10 |
| | PROMO | 0.900 | 0.900 | 10 |
| | SAFE | 0.900 | 0.900 | 10 |

Read these with the caveats in `ml/METRICS.md`: only 33 SCAM messages are in the public
test split; the 30 Indian samples are hand-written, not real traffic, and were written by
the same assistant as the later training rows, so that score is optimistic. The public
data's SCAM/PROMO labels were assigned by an AI assistant and have not been reviewed by a
person. Real messages will score lower. The `[SCORE]` shown is the model's softmax output,
not a calibrated confidence, and it often reads `1.00`.

**On-device behaviour** (Android emulator API 36, x86_64, debug build; run
`connectedDebugAndroidTest` and read logcat tag `ScamStopBench`):

| Path | Median | 95th percentile | Max |
|---|---|---|---|
| Rule decides (Bank OTP), 50 warm runs | 33.6 ms | 124.4 ms | 223.8 ms |
| Model decides (KYC Phishing), 50 warm runs | 36.0 ms | 92.1 ms | 134.2 ms |
| Model decides (Normal Chat), 50 warm runs | 29.9 ms | 116.9 ms | 212.5 ms |

Latency covers the rules and inference, not the database write. Both paths come out
similar here, so on this emulator the model is not the slow part (I did not profile the
rest). The first
messages after a cold process start took 0.19 to 2.2 s in a four-message run. These are
emulator numbers; they say nothing about a phone.

**Tests** (`.\gradlew.bat assembleDebug test`): 99 unit tests pass on both the debug and
release variants (rule order, pipeline, quarantine restore/purge, receiver, notifier,
Guardian/Console UI, Simulator presets, rule add/remove, notification suppression). 3
on-device tests passed at the previous milestone
(`connectedDebugAndroidTest`), including one that runs every Simulator preset through the
real TFLite model and checks that it gets the verdict its label promises.

## Privacy and offline guarantees

- The app requests only `RECEIVE_SMS` and `POST_NOTIFICATIONS` (checked with `aapt dump
  permissions`). There is **no `INTERNET` permission**, so it cannot send anything off the
  device. It also ran in airplane mode in testing.
- Notification access is optional and granted by you in system settings; see above for what
  is read. With no internet permission, none of it can leave the device.
- Android backup and device transfer are disabled (`allowBackup="false"` plus data
  extraction rules for cloud backup and device transfer).
- `READ_SMS` is not requested. ScamStop only sees messages as they arrive.
- Allowed (`SAFE`) messages are logged **without** their body.
- The model, vocabulary and IDF are generated together by `ml/train.py`. They are never
  edited by hand.

## Quarantine is non-destructive, and it does not block anything

ScamStop is **not** the default SMS app, so it cannot stop a message reaching your inbox.
The original SMS stays in your messaging app. ScamStop keeps its own copy and warns you.
The app says this on screen.

- **Restore** marks ScamStop's copy as restored and removes it from the list. It does not
  write anything to the system inbox, because the original was never removed.
- **Purge Quarantine** deletes ScamStop's quarantined copies and erases the message text
  kept in its log. Messages you restored are kept, and log rows keep their sender, verdict
  and score. Neither action touches your messaging app.
- Test messages from the Simulator exist only inside ScamStop; the UI says so.
- A mode where ScamStop is the default SMS app and truly diverts spam (`ROLE_SMS`) is a
  stretch goal and is **not implemented**.

## Install (sideloading)

```
cd android
.\gradlew.bat assembleDebug
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Then open the app once and allow SMS and notifications. Until it has been opened, and again
after a force stop, Android does not deliver SMS broadcasts to it.

**Restricted settings (Android 13 and later).** An app installed outside the Play Store,
for example by tapping an APK in a file manager, can have its SMS permission held back
and greyed out. Open **Settings > Apps > ScamStop**, tap the three-dot menu, choose
**Allow restricted settings**, then allow SMS. The app shows this hint when SMS is off. This
describes Android's behaviour; it has not been tried on a physical phone here. Installing
with `adb install` as above did not hit it on the emulator.

## Build, test, retrain

```
cd android
.\gradlew.bat assembleDebug          # build
.\gradlew.bat test                   # unit and Robolectric tests
.\gradlew.bat connectedDebugAndroidTest   # needs an emulator or device

ml\venv\Scripts\python.exe ml\train.py    # retrain; regenerates model, vocab, IDF,
                                          # model_meta.json, parity fixtures, METRICS.md
```

Layout: `android/` is the app (Java 11, XML views, Room, TensorFlow Lite; minSdk 21,
targetSdk 36) and `ml/` is training and export (Python 3.11, scikit-learn, Keras).

## Known limits

- It cannot block or delete an SMS; see above.
- The model is trained mostly on UK and Singapore English SMS plus 250 hand-written Indian
  rows. Do not treat any accuracy figure here as a real-world rate.
- The seeded bank sender codes are a starting list that has not been checked against the
  TRAI header registry.
- A link-free scam sent under a listed bank header, or a scam that asks you to call a phone
  number, can be allowed by the sender rule, because only links are checked.
- With alert hiding on, a scam's only lasting sign is ScamStop's silent warning, which is
  easy to miss. The messaging app may buzz once before its alert is dismissed.
- When a notification shows a name, only the text can be compared. If two senders send
  identical text within 15 seconds and only one is flagged (for example by your sender
  blocklist), the other's named notification could be dismissed.
- A second unread spam message in the same conversation is recognised only while ScamStop's
  process is still alive; otherwise the notification is left alone.
- Android 15 and later can hide the text of messages that contain one-time codes from
  notification listeners. Such a notification cannot be matched, so it stays.
- On an emulator that was still booting and very overloaded, Android stopped ScamStop twice
  ("not responding") before it finished checking an SMS, so those two messages were not
  checked. It did not recur once the emulator had settled.

## Licences

The Developer Console uses JetBrains Mono, which is licensed under the SIL Open Font
License 1.1. The licence text ships in the app at
`android/app/src/main/assets/OFL-JetBrainsMono.txt`.
