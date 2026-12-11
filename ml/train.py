"""Train, evaluate and export the 3-class SMS classifier.

    ml\\venv\\Scripts\\python.exe ml\\train.py

Writes the model, vocabulary, IDF and model_meta.json to the app assets, the Java
parity fixtures to the app test resources, and metrics to ml/METRICS.md.
"""
import collections
import csv
import hashlib
import json
import os
import re
from pathlib import Path

os.environ.setdefault("TF_ENABLE_ONEDNN_OPTS", "0")

import numpy as np
import tensorflow as tf
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.metrics import classification_report, confusion_matrix
from sklearn.model_selection import train_test_split

from preprocess import tokenize

ML = Path(__file__).resolve().parent
APP = ML.parent / "android" / "app" / "src"
ASSETS = APP / "main" / "assets"
FIXTURES = APP / "test" / "resources" / "parity_fixtures.json"

LABELS = ["SAFE", "PROMO", "SCAM"]  # model output order
SCAM_THRESHOLD = 0.5
PROMO_THRESHOLD = 0.5
MAX_FEATURES = 3000
SEED = 42
# Hand-written Indian rows count this many times, both when choosing the vocabulary
# (and IDF) and in the training loss. The public data is mostly UK/Singapore SMS.
INDIA_WEIGHT = 3

FIXTURE_TEXTS = [
    "Dear customer your SBI account will be blocked today. Verify at http://sbi-kyc.xyz/v",
    "₹500 debited, Rs.200 left. INR 40 fee. Call 9812001122 or visit www.example.in",
    "482913 is your OTP. Do NOT share it!!",
    "Congratulations!!! You WON £1000 cash $$ claim at bit.ly/win99 now now now",
    "Aapka KYC update karein, warna khata band. ब्लॉक",
    "İstanbul offers first-class fares, drs and hrs are not money",
    "",
    "zzzz qqqq",
]


def read_csv(path):
    with open(path, encoding="utf-8", errors="replace", newline="") as f:
        return [(r["label"].strip(), (r["message"] or "").strip()) for r in csv.DictReader(f)]


def message_key(message):
    """Key used by spam_labels.json."""
    return hashlib.sha1(" ".join(message.lower().split()).encode()).hexdigest()


def template_key(message):
    """Messages differing only in numbers or punctuation must not straddle splits."""
    return re.sub("[0-9]+", "0", " ".join(tokenize(message)))


def load_public():
    spam_labels = json.loads((ML / "spam_labels.json").read_text())
    rows = {}
    for name in ("dataset1.csv", "dataset2.csv", "dataset3.csv"):
        for label, message in read_csv(ML / name):
            if label not in ("ham", "spam") or not tokenize(message):
                continue
            verdict = "SAFE" if label == "ham" else spam_labels[message_key(message)]
            rows.setdefault(template_key(message), (message, verdict))
    return list(rows.values())


def load_samples(name):
    return [(message, label) for label, message in read_csv(ML / "data" / name)]


def evaluate(interpreter, vectorizer, rows):
    inp = interpreter.get_input_details()[0]["index"]
    out = interpreter.get_output_details()[0]["index"]
    x = vectorizer.transform([m for m, _ in rows]).toarray().astype(np.float32)
    predicted = []
    for row in x:
        interpreter.set_tensor(inp, row[None, :])
        interpreter.invoke()
        p = dict(zip(LABELS, interpreter.get_tensor(out)[0]))
        if p["SCAM"] >= SCAM_THRESHOLD:
            predicted.append("SCAM")
        elif p["PROMO"] >= PROMO_THRESHOLD:
            predicted.append("PROMO")
        else:
            predicted.append("SAFE")
    truth = [v for _, v in rows]
    order = ["SCAM", "PROMO", "SAFE"]
    return {
        "report": classification_report(truth, predicted, labels=order, output_dict=True, zero_division=0),
        "confusion": confusion_matrix(truth, predicted, labels=order).tolist(),
        "support": len(rows),
    }


def markdown(title, result):
    lines = [f"## {title} ({result['support']} messages)", "",
             "| Class | Precision | Recall | F1 | Support |", "|---|---|---|---|---|"]
    for name in ("SCAM", "PROMO", "SAFE"):
        r = result["report"][name]
        lines.append(f"| {name} | {r['precision']:.3f} | {r['recall']:.3f} | {r['f1-score']:.3f} | {int(r['support'])} |")
    lines += ["", "Confusion matrix (rows = truth, columns = predicted):", "",
              "| | SCAM | PROMO | SAFE |", "|---|---|---|---|"]
    for name, row in zip(("SCAM", "PROMO", "SAFE"), result["confusion"]):
        lines.append(f"| **{name}** | " + " | ".join(map(str, row)) + " |")
    return "\n".join(lines) + "\n"


def main():
    tf.keras.utils.set_random_seed(SEED)
    tf.config.experimental.enable_op_determinism()

    public = load_public()
    india_eval = load_samples("india_eval.csv")
    eval_keys = {template_key(m) for m, _ in india_eval}
    public = [r for r in public if template_key(r[0]) not in eval_keys]

    train, rest = train_test_split(public, test_size=0.3, random_state=SEED, stratify=[v for _, v in public])
    val, test = train_test_split(rest, test_size=0.5, random_state=SEED, stratify=[v for _, v in rest])
    india_train = load_samples("india_train.csv")
    assert not eval_keys & {template_key(m) for m, _ in india_train}, "India eval leaked into training"
    train = train + india_train

    vectorizer = TfidfVectorizer(analyzer=tokenize, max_features=MAX_FEATURES, min_df=2)

    # sample_weight cannot influence which terms make the vocabulary, so repeat the rows here.
    vectorizer.fit([m for m, _ in train + india_train * (INDIA_WEIGHT - 1)])

    def arrays(rows):
        x = vectorizer.transform([m for m, _ in rows])
        return x.toarray().astype(np.float32), np.array([LABELS.index(v) for _, v in rows])

    x_train, y_train = arrays(train)
    x_val, y_val = arrays(val)
    counts = np.bincount(y_train)
    # Square root of the inverse frequency: lifts SCAM recall without swamping SAFE.
    weights = {i: float(np.sqrt(len(y_train) / (len(LABELS) * c))) for i, c in enumerate(counts)}

    sample_weights = np.array([weights[y] for y in y_train], dtype=np.float32)
    sample_weights[-len(india_train):] *= INDIA_WEIGHT  # india_train is the tail of train

    model = tf.keras.Sequential([
        tf.keras.Input(shape=(x_train.shape[1],)),
        tf.keras.layers.Dense(32, activation="relu"),
        tf.keras.layers.Dropout(0.4),
        tf.keras.layers.Dense(len(LABELS), activation="softmax"),
    ])
    model.compile(optimizer=tf.keras.optimizers.Adam(0.005), loss="sparse_categorical_crossentropy",
                  metrics=["accuracy"])
    model.fit(x_train, y_train, validation_data=(x_val, y_val), epochs=60, batch_size=64, verbose=0,
              sample_weight=sample_weights,
              callbacks=[tf.keras.callbacks.EarlyStopping(patience=5, restore_best_weights=True)])

    tflite = tf.lite.TFLiteConverter.from_keras_model(model).convert()
    ASSETS.mkdir(parents=True, exist_ok=True)
    (ASSETS / "scamstop_model.tflite").write_bytes(tflite)
    vocab = {term: int(i) for term, i in vectorizer.vocabulary_.items()}
    (ASSETS / "tfidf_vocab.json").write_text(json.dumps(vocab, sort_keys=True))
    (ASSETS / "tfidf_idf.json").write_text(json.dumps(vectorizer.idf_.tolist()))
    (ASSETS / "model_meta.json").write_text(json.dumps({
        "labels": LABELS,
        "thresholds": {"SCAM": SCAM_THRESHOLD, "PROMO": PROMO_THRESHOLD},
        "vocabSize": len(vocab),
    }, indent=2))

    # Small vocabulary so the fixtures stay readable and independent of the datasets.
    fixture_vectorizer = TfidfVectorizer(analyzer=tokenize)
    matrix = fixture_vectorizer.fit_transform(FIXTURE_TEXTS).toarray()
    FIXTURES.parent.mkdir(parents=True, exist_ok=True)
    FIXTURES.write_text(json.dumps({
        "vocab": {t: int(i) for t, i in fixture_vectorizer.vocabulary_.items()},
        "idf": fixture_vectorizer.idf_.tolist(),
        "cases": [{"text": t, "tokens": tokenize(t), "vector": row.tolist()}
                  for t, row in zip(FIXTURE_TEXTS, matrix)],
    }, indent=1, sort_keys=True))

    interpreter = tf.lite.Interpreter(model_content=tflite)
    interpreter.allocate_tensors()
    test_result = evaluate(interpreter, vectorizer, test)
    india_result = evaluate(interpreter, vectorizer, india_eval)

    split = {n: dict(collections.Counter(v for _, v in r))
             for n, r in (("train", train), ("validation", val), ("test", test))}
    report = "\n".join([
        "# Model metrics",
        "",
        "Generated by `ml/train.py` from the exported TFLite model. Do not hand-edit.",
        "",
        f"Thresholds: SCAM >= {SCAM_THRESHOLD}, then PROMO >= {PROMO_THRESHOLD}, else SAFE. "
        f"Vocabulary: {len(vocab)} terms. Model size: {len(tflite) / 1024:.0f} KB.",
        f"Split sizes: {json.dumps(split)}",
        "",
        markdown("Held-out test split", test_result),
        markdown("Held-out Indian bank/UPI samples", india_result),
        "## Limitations",
        "",
        "- Most public data is English SMS from the UK and Singapore, so the test split says",
        "  little about Indian traffic.",
        f"- All Indian rows ({len(india_train)} training, {len(india_eval)} held out) are hand-written, not real messages.",
        "  The held-out set is small: one message moves a class's recall by 10 points.",
        "- The held-out Indian set is not fully independent. The same AI assistant wrote it and",
        "  the later training rows, and those rows were added after seeing the first score.",
        "  No training row shares half or more of its words with a held-out row, but the",
        "  scam themes overlap, so expect real messages to score lower.",
        "- `SCAM`/`PROMO`/`SAFE` labels for the public spam rows were assigned by an AI",
        "  assistant reading a 90-character preview of each; they have not been reviewed",
        "  by a person.",
        "",
    ])
    (ML / "METRICS.md").write_text(report, encoding="utf-8")
    print(report)


if __name__ == "__main__":
    main()
