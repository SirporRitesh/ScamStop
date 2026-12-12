package com.riteshsirpor.scamstop.notify;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.riteshsirpor.scamstop.data.Verdict;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSystemClock;

import java.time.Duration;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SuppressionStoreTest {

    private static final String SENDER = "+919812001122";
    private static final String BODY = "Your KYC expired. Verify at http://bad.example";

    private final SuppressionStore store = SuppressionStore.get();

    @Before
    public void setUp() {
        store.clear();
    }

    private static void advance(long ms) {
        ShadowSystemClock.advanceBy(Duration.ofMillis(ms));
    }

    @Test
    public void matchesAFlaggedMessageOnceOnly() {
        store.add(SENDER, BODY, Verdict.SCAM);

        assertEquals(Verdict.SCAM, store.consume(SENDER, BODY));
        assertNull(store.consume(SENDER, BODY));
    }

    @Test
    public void entryIsLiveUpToTheTtlAndGoneAfterIt() {
        store.add(SENDER, BODY, Verdict.PROMO);
        advance(14_900);
        assertEquals(Verdict.PROMO, store.consume(SENDER, BODY));

        store.add(SENDER, BODY, Verdict.PROMO);
        advance(15_001);
        assertNull(store.consume(SENDER, BODY));
    }

    @Test
    public void safeMessagesAreNeverSuppressed() {
        store.add(SENDER, BODY, Verdict.SAFE);

        assertNull(store.consume(SENDER, BODY));
        assertFalse(store.wasFlagged(SENDER, BODY));
    }

    @Test
    public void theBodyMustMatchAndAnotherNumberNeverDoes() {
        store.add(SENDER, BODY, Verdict.SCAM);

        assertNull(store.consume("+919812003344", BODY));
        assertNull(store.consume(SENDER, "123456 is your OTP"));
        assertNull(store.consume(SENDER, "Your KYC expired."));
        assertNull(store.consume(null, BODY));
        assertNull(store.consume(SENDER, null));
        assertEquals(Verdict.SCAM, store.consume(SENDER, BODY));
    }

    /** Messaging apps show the contact or business name instead of the number or header. */
    @Test
    public void aContactOrBusinessNameMatchesOnTheBodyAlone() {
        for (String name : new String[]{"Mummy", "Mum 2", "HDFC Bank", "\u092e\u093e\u0901"}) {
            store.add("+918530431602", BODY, Verdict.SCAM);
            assertTrue(name, store.wasFlagged(name, BODY));
            assertNull(name, store.consume(name, "See you at 5"));
            assertEquals(name, Verdict.SCAM, store.consume(name, BODY));
        }
    }

    @Test
    public void aNameDoesNotReviveAnExpiredEntry() {
        store.add(SENDER, BODY, Verdict.SCAM);
        advance(15_001);

        assertNull(store.consume("Mummy", BODY));
    }

    @Test
    public void phoneNumbersMatchHoweverTheMessagingAppFormatsThem() {
        for (String shown : new String[]{
                "+91 98120 01122", "098120 01122", "‪+91 98120-01122‬"}) {
            store.add(SENDER, BODY, Verdict.SCAM);
            assertEquals(shown, Verdict.SCAM, store.consume(shown, BODY));
        }
    }

    @Test
    public void headersIgnoreCaseButShortCodesMustBeExact() {
        store.add("VM-SHOPIT-P", "Big sale", Verdict.PROMO);
        assertEquals(Verdict.PROMO, store.consume("vm-shopit-p", "Big sale"));

        store.add("56767", "Big sale", Verdict.PROMO);
        assertNull(store.consume("156767", "Big sale"));
    }

    @Test
    public void whitespaceDifferencesDoNotMatter() {
        store.add(SENDER, "Verify now\nat  bad.example ", Verdict.SCAM);

        assertEquals(Verdict.SCAM, store.consume(SENDER, "Verify now at bad.example"));
    }

    @Test
    public void usedAndExpiredEntriesAreStillKnownAsFlagged() {
        store.add(SENDER, BODY, Verdict.SCAM);
        store.consume(SENDER, BODY);
        advance(60_000);

        assertTrue(store.wasFlagged(SENDER, BODY));
    }
}
