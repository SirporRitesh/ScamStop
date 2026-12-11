package com.riteshsirpor.scamstop.ml;

import static org.junit.Assert.assertEquals;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

/** The exported model loads and runs on the bundled TFLite runtime. */
@RunWith(AndroidJUnit4.class)
public class SmsClassifierTest {

    @Test
    public void returnsThreeProbabilities() throws Exception {
        try (SmsClassifier classifier = new SmsClassifier(
                InstrumentationRegistry.getInstrumentation().getTargetContext())) {
            float[] p = classifier.predict("Your OTP is 482913. Do not share it.");
            assertEquals(3, p.length);
            assertEquals(1f, p[0] + p[1] + p[2], 1e-4f);
        }
    }
}
