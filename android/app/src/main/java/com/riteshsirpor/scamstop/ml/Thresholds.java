package com.riteshsirpor.scamstop.ml;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;

/** Verdict thresholds from the model_meta.json that ml/train.py writes with the model. */
public final class Thresholds {

    public final float scam;
    public final float promo;

    private Thresholds(float scam, float promo) {
        this.scam = scam;
        this.promo = promo;
    }

    public static Thresholds fromAssets(Context context) throws IOException, JSONException {
        JSONObject meta = new JSONObject(SmsClassifier.readAsset(context, "model_meta.json"));
        JSONArray labels = meta.getJSONArray("labels");
        if (!"SAFE".equals(labels.getString(SmsClassifier.SAFE))
                || !"PROMO".equals(labels.getString(SmsClassifier.PROMO))
                || !"SCAM".equals(labels.getString(SmsClassifier.SCAM))) {
            throw new IllegalStateException("Unexpected model label order: " + labels);
        }
        JSONObject thresholds = meta.getJSONObject("thresholds");
        return new Thresholds(
                (float) thresholds.getDouble("SCAM"), (float) thresholds.getDouble("PROMO"));
    }
}
