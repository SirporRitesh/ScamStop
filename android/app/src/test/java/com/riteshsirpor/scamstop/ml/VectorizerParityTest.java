package com.riteshsirpor.scamstop.ml;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Scanner;

/** Java preprocessing must match ml/preprocess.py on the fixtures written by ml/train.py. */
public class VectorizerParityTest {

    private static JSONObject fixtures;
    private static Vectorizer vectorizer;

    @BeforeClass
    public static void load() throws Exception {
        try (InputStream in = VectorizerParityTest.class.getResourceAsStream("/parity_fixtures.json");
             Scanner scanner = new Scanner(in, StandardCharsets.UTF_8.name()).useDelimiter("\\A")) {
            fixtures = new JSONObject(scanner.next());
        }
        vectorizer = Vectorizer.fromJson(
                fixtures.getJSONObject("vocab").toString(),
                fixtures.getJSONArray("idf").toString());
    }

    @Test
    public void tokensMatchPython() throws Exception {
        JSONArray cases = fixtures.getJSONArray("cases");
        for (int i = 0; i < cases.length(); i++) {
            JSONObject c = cases.getJSONObject(i);
            List<String> expected = new ArrayList<>();
            JSONArray tokens = c.getJSONArray("tokens");
            for (int j = 0; j < tokens.length(); j++) {
                expected.add(tokens.getString(j));
            }
            assertEquals(c.getString("text"), expected, Vectorizer.tokenize(c.getString("text")));
        }
    }

    @Test
    public void vectorsMatchPython() throws Exception {
        JSONArray cases = fixtures.getJSONArray("cases");
        for (int i = 0; i < cases.length(); i++) {
            JSONObject c = cases.getJSONObject(i);
            JSONArray values = c.getJSONArray("vector");
            float[] expected = new float[values.length()];
            for (int j = 0; j < expected.length; j++) {
                expected[j] = (float) values.getDouble(j);
            }
            assertArrayEquals(c.getString("text"), expected,
                    vectorizer.transform(c.getString("text")), 1e-6f);
        }
    }
}
