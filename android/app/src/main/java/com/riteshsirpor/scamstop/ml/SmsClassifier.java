package com.riteshsirpor.scamstop.ml;

import android.content.Context;
import android.content.res.AssetFileDescriptor;

import org.json.JSONException;
import org.tensorflow.lite.Interpreter;

import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;

/** Loads the bundled model and returns class probabilities in model_meta.json label order. */
public final class SmsClassifier implements Classifier, AutoCloseable {

    public static final int SAFE = 0;
    public static final int PROMO = 1;
    public static final int SCAM = 2;

    private final Vectorizer vectorizer;
    private final Interpreter interpreter;

    public SmsClassifier(Context context) throws IOException, JSONException {
        vectorizer = Vectorizer.fromJson(
                readAsset(context, "tfidf_vocab.json"), readAsset(context, "tfidf_idf.json"));
        try (AssetFileDescriptor fd = context.getAssets().openFd("scamstop_model.tflite");
             FileInputStream in = new FileInputStream(fd.getFileDescriptor())) {
            interpreter = new Interpreter(in.getChannel().map(
                    FileChannel.MapMode.READ_ONLY, fd.getStartOffset(), fd.getDeclaredLength()));
        }
    }

    @Override
    public float[] predict(String message) {
        float[][] output = new float[1][3];
        interpreter.run(new float[][]{vectorizer.transform(message)}, output);
        return output[0];
    }

    @Override
    public void close() {
        interpreter.close();
    }

    static String readAsset(Context context, String name) throws IOException {
        try (InputStream in = context.getAssets().open(name)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) != -1; ) {
                out.write(buffer, 0, n);
            }
            return out.toString("UTF-8");
        }
    }
}
