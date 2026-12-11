# ScamStop: 3-minute live demo

Goal: show a working two-stage detector, explain the design choices, and be honest about
its limits. Timings are a guide for one run-through.

## Before you start (not part of the 3 minutes)

- Install the debug APK and **open the app once** (Android only delivers SMS to an app that
  has been opened). Allow SMS and notifications.
- In Guardian View tap **Purge Quarantine** so the list starts empty.
- Turn on **airplane mode**. You will point at it later.
- Open the app in **Guardian View**.
- Optional, on an emulator: have `adb emu sms send +919812001122 "<text>"` ready in a
  terminal to send a real SMS while the app is closed.
- Expect alert volume to drop after several alerts in a row; Android's notification
  cooldown can do this.

## 0:00 to 0:30. The pitch, Guardian View

> "ScamStop classifies incoming SMS on the phone itself. No server, no account, and the
> APK has no internet permission. This is the screen I would give a relative."

- Point at the status card: **Protection is on**, in plain English.
- Tap **Scam** under Test Protection. The result line reads "This looks like a scam. Do not
  tap links or share your OTP.", an alert pops up, and the message appears below.
- Point at the note: real messages also stay in the messaging app; ScamStop keeps its own
  copy and warns. It does not claim to block anything.

## 0:30 to 1:30. How it decides, Developer Console

Tap **Developer view**.

> "Same database, different view. Each message goes through rules first, then a small
> TFLite model for whatever the rules did not decide."

Run the presets in this order and read the telemetry line each time
(`[STAGE]`, `[SCORE]`, `[LATENCY_MS]`, `[VERDICT]`):

| Preset | Expected line | What to say |
|---|---|---|
| KYC Phishing | `TFLITE`, `SCAM` | "No rule matched, so the model decided." |
| DLT Promo (-P) | `RULE`, `PROMO`, score `--` | "India's `-P` header means promotional. A rule decides, with no model call." |
| Bank OTP | `RULE`, `SAFE` | "A real bank sender with no link is allowed by rule." |
| Bank OTP + Phishing Link | `TFLITE`, `SCAM` | "Same trusted sender, but there is a link. The allowlist steps aside and the model catches it. A trusted header is not a free pass." |
| Normal Chat | `TFLITE`, `SAFE` | "Everyday text goes through." |

Mention the latency: tens of milliseconds warm on the emulator (see the README for the
measured medians), and that the `[SCORE]` is a raw model output, not a calibrated
confidence, so a `1.00` is not a promise.

## 1:30 to 2:00. The rules are editable, live

Scroll to **// RULES**.

- Type `dinner` in `keyword_blocklist` and tap **ADD**.
- Run **Normal Chat** again. It is now `RULE`, `SCAM`, matched by your keyword.
- Tap **DEL** on the keyword and run it again. Back to `TFLITE`, `SAFE`.

> "First match wins: blocklists, then the allowlist, then the `-P` rule, then the model.
> The order is tested."

## 2:00 to 2:30. Quarantine is non-destructive

Tap **Simple view**.

- Tap **Restore** on one item. It leaves the list. Explain: restore only marks ScamStop's
  copy; the original SMS was never removed from the inbox.
- Tap **Purge Quarantine** and read the dialog: it deletes ScamStop's copies and the
  message text in its log, keeps anything you restored, and does not change the messaging
  app. Confirm.

## 2:30 to 3:00. Honest numbers, then questions

> "On a held-out split of public data, SCAM precision is 0.86 and recall 0.76, but that is
> only 33 scam messages. On 30 hand-written Indian messages it scored perfectly, which I
> treat as optimistic because I wrote both sets."

- Point at the airplane icon: everything you just saw ran offline.

### Questions to expect

- **Why not block the message?** Only the default SMS app can stop a message reaching the
  inbox. Becoming that app is a stretch goal I did not build; it needs a compose screen,
  MMS handling and saving every message.
- **How do you know the model works on real Indian SMS?** I do not. The Indian data is
  hand-written and small; the README lists the limits.
- **Why a custom Java vectorizer?** The model expects the exact TF-IDF vector Python
  produced. A parity test compares Java against Python on shared fixtures.
- **What would you do next?** Real, human-reviewed labels; checking the bank sender list
  against the TRAI registry; catching link-free scams that ask for a phone call.
