package com.riteshsirpor.scamstop.ml;

/** Stage 2 model. Exists so JVM tests can run the pipeline without the Android TFLite library. */
public interface Classifier {

    /** Class probabilities in SmsClassifier.SAFE, PROMO, SCAM order. */
    float[] predict(String message);
}
