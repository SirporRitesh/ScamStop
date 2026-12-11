"""Text preprocessing shared with the Java vectorizer.

Mirrored in android/app/src/main/java/com/riteshsirpor/scamstop/ml/Vectorizer.java.
Change both together; train.py regenerates the parity fixtures.
"""
import re

# Explicit ASCII classes only: \s, \d and \b differ between Python and Java.
URL = re.compile(
    r"(?:https?://|www\.)[^ \t\r\n]+"
    r"|[a-z0-9-]+(?:\.[a-z0-9-]+)*\."
    r"(?:com|in|ly|co|net|org|io|me|xyz|info|site|top|live)(?![a-z0-9])(?:/[^ \t\r\n]*)?"
)
MONEY = re.compile("₹|£|\\$|(?<![a-z])(?:rs|inr)(?![a-z])")
LONG_NUMBER = re.compile(r"[0-9]{5,}")
SEPARATOR = re.compile(r"[^a-z0-9]+")


def tokenize(text):
    text = text.lower()
    text = URL.sub(" urltoken ", text)
    text = MONEY.sub(" moneytoken ", text)
    text = LONG_NUMBER.sub(" longnumber ", text)
    return [t for t in SEPARATOR.split(text) if len(t) > 1]
