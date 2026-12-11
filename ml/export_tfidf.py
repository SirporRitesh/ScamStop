import joblib
import json

# Load vectorizer using joblib
vectorizer = joblib.load('scamstop_vectorizer.pkl')

# Export vocabulary (token -> index)
vocab = vectorizer.vocabulary_

# Fix: convert all values to plain Python ints
vocab = {k: int(v) for k, v in vocab.items()}
with open('tfidf_vocab.json', 'w') as f:
    json.dump(vocab, f)

# Export IDF values (array)
idf_values = vectorizer.idf_.tolist()
with open('tfidf_idf.json', 'w') as f:
    json.dump(idf_values, f)

# Print max features
print("Max features:", len(vocab))
