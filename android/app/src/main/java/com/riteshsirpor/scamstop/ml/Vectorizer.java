package com.riteshsirpor.scamstop.ml;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * TF-IDF vectorizer matching ml/preprocess.py and scikit-learn's TfidfVectorizer defaults
 * (raw term counts, smoothed IDF, L2 norm). Change both together.
 */
public final class Vectorizer {

    private static final Pattern URL = Pattern.compile(
            "(?:https?://|www\\.)[^ \\t\\r\\n]+"
                    + "|[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\."
                    + "(?:com|in|ly|co|net|org|io|me|xyz|info|site|top|live)(?![a-z0-9])(?:/[^ \\t\\r\\n]*)?");
    private static final Pattern MONEY = Pattern.compile("₹|£|\\$|(?<![a-z])(?:rs|inr)(?![a-z])");
    private static final Pattern LONG_NUMBER = Pattern.compile("[0-9]{5,}");
    private static final Pattern SEPARATOR = Pattern.compile("[^a-z0-9]+");

    private final Map<String, Integer> vocab;
    private final double[] idf;

    private Vectorizer(Map<String, Integer> vocab, double[] idf) {
        if (vocab.size() != idf.length) {
            throw new IllegalArgumentException(
                    "Vocabulary has " + vocab.size() + " terms but IDF has " + idf.length);
        }
        this.vocab = vocab;
        this.idf = idf;
    }

    public static Vectorizer fromJson(String vocabJson, String idfJson) throws JSONException {
        JSONObject object = new JSONObject(vocabJson);
        Map<String, Integer> vocab = new HashMap<>();
        for (Iterator<String> keys = object.keys(); keys.hasNext(); ) {
            String term = keys.next();
            vocab.put(term, object.getInt(term));
        }
        JSONArray array = new JSONArray(idfJson);
        double[] idf = new double[array.length()];
        for (int i = 0; i < idf.length; i++) {
            idf[i] = array.getDouble(i);
        }
        return new Vectorizer(vocab, idf);
    }

    static List<String> tokenize(String text) {
        text = text.toLowerCase(Locale.ROOT);
        text = URL.matcher(text).replaceAll(" urltoken ");
        text = MONEY.matcher(text).replaceAll(" moneytoken ");
        text = LONG_NUMBER.matcher(text).replaceAll(" longnumber ");
        List<String> tokens = new ArrayList<>();
        for (String token : SEPARATOR.split(text)) {
            if (token.length() > 1) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    public float[] transform(String text) {
        double[] weights = new double[idf.length];
        for (String token : tokenize(text)) {
            Integer index = vocab.get(token);
            if (index != null) {
                weights[index] += idf[index];
            }
        }
        double sumOfSquares = 0;
        for (double w : weights) {
            sumOfSquares += w * w;
        }
        float[] vector = new float[weights.length];
        if (sumOfSquares > 0) {
            double norm = Math.sqrt(sumOfSquares);
            for (int i = 0; i < weights.length; i++) {
                vector[i] = (float) (weights[i] / norm);
            }
        }
        return vector;
    }
}
