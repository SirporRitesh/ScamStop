# ScamStop

On-device SMS spam/phishing detector for Android. A live technical-interview demo,
not a Play Store product.

## Stack
- App: Java 11, XML views, Room, TensorFlow Lite. minSdk 21, targetSdk 36.
- ML: Python 3.11, scikit-learn (TF-IDF), Keras, converted to TFLite.
- Layout: `android/` (app), `ml/` (training and export).

## Architecture
One pipeline, two entry points:

    SmsReceiver ─┐
                 ├─> MessagePipeline: Stage 1 rules -> Stage 2 TFLite -> Room -> notification
    Simulator  ──┘

- `rules/`: Stage 1, deterministic rules stored in Room.
- `ml/`: Stage 2, Java TF-IDF vectorizer and TFLite interpreter.
- `data/`: Room entities and DAOs (rules, verdict log, quarantine).
- `sms/`, `notify/`, `ui/`: receiver, alerts, screens.

## Two-stage detection
Stage 1 is the fast path. Stage 2 runs only on messages no rule decided.
First match wins:

1. Sender blocklist -> quarantine.
2. Keyword blocklist (user-defined) -> quarantine.
3. OTP/bank allowlist -> allow. A rule matches on sender, and never allows a message
   containing a URL. The word "OTP" alone must not allow a message.
4. TFLite classifier -> quarantine at or above the threshold, otherwise allow.

Every verdict records stage, reason, score (classifier only; `--` for rules), measured
latency and action. Allowed messages are logged without their body.

## Quarantine, never hard-delete
- A flagged message is copied into a Room quarantine with sender, body, verdict reason
  and score.
- The user can restore a message, or "Purge Quarantine" in one tap. Both act on
  ScamStop's own data only.
- When ScamStop is not the default SMS app, the original stays in the system inbox.
  The UI and README must say so and must not claim to block or delete it.
- Optional `ROLE_SMS` default-handler mode (stretch, after M3): quarantined spam is not
  written to the system inbox. Restore writes it there. It also requires SMS/MMS
  receivers, a compose activity, a respond-via-message service and saving every allowed
  message to the provider, so it never blocks M0-M3.

## UI direction (M3): terminal console
- Background `#0A0E0C`; text and borders phosphor green (`#22C55E`, `#00FF66`);
  amber and red for threat alerts.
- JetBrains Mono, bundled in the app with its OFL licence.
- Live telemetry per message: `[SENDER]`, `[STAGE: RULE|TFLITE]`, `[SCORE]`,
  `[LATENCY_MS]`, `[ACTION: QUARANTINED|ALLOWED]`.
- Inline keyword and sender rule manager inside the console.

## Rules for this repo
- Shell is Windows PowerShell 5.1: no `&&` or `||`. Use `;` for independent commands
  and `A; if ($?) { B }` when B depends on A.
- Build from `android/`: `.\gradlew.bat assembleDebug`; tests: `.\gradlew.bat test`.
- Python runs in `ml\venv`, with pinned versions in `ml/requirements.txt`.
- Preprocessing parity: Java vectorizer output must match Python on shared test
  fixtures. Change both together.
- Model, vocabulary and IDF files are generated together by one script. Never hand-edit
  or update one alone.

## Scope guardrails
- Fully offline: no INTERNET permission, backend, analytics or accounts.
- No DI framework, multi-module setup, or abstraction with a single user.
- No foreground service or polling. A manifest `BroadcastReceiver` with `goAsync()`.
- Permissions for M0-M3: `RECEIVE_SMS`, `POST_NOTIFICATIONS` (Android 13+). No
  `READ_SMS` unless inbox scanning or default-handler mode is added. The app must stay
  usable through the Simulator if either is denied.
- Every claim in the UI or README must be something the code does and a measured number.

## Roadmap
One milestone per branch, branched from `main`.

| Milestone | Branch | Done when |
|---|---|---|
| M0 Project and model | `feat/m0-foundation-model` | App builds and launches in Java (Kotlin/Compose removed). One script trains, evaluates and exports model, vocabulary and IDF. Spam precision/recall recorded for the TFLite model, including Indian bank/UPI samples. |
| M1 Storage and inference | `feat/m1-inference-room` | Both stages, quarantine (restore, purge) and Room work through `MessagePipeline`. Parity, rule-order and quarantine tests pass. |
| M2 Interception and alerts | `feat/m2-sms-alerts` | An emulator-sent SMS is classified, stored and notified with the app closed. Permission denial handled. |
| M3 Demo UI | `feat/m3-demo-ui` | Terminal console with telemetry, quarantine view, rule manager, one-tap Simulator (phishing, OTP, ham), README and demo script. Works in airplane mode. |

## Workflow
- Work on one milestone only.
- When it's done: run build and tests, report real results, then STOP.
- Do not commit, merge or push until the user approves.
- Do not start the next milestone until the current one is merged.
