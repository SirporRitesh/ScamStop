package com.riteshsirpor.scamstop.rules;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.riteshsirpor.scamstop.TestDb;
import com.riteshsirpor.scamstop.data.AppDatabase;
import com.riteshsirpor.scamstop.data.KeywordBlock;
import com.riteshsirpor.scamstop.data.SenderBlock;
import com.riteshsirpor.scamstop.data.Verdict;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class RuleEngineTest {

    private AppDatabase db;
    private RuleEngine engine;

    @Before
    public void setUp() {
        db = TestDb.create();
        engine = new RuleEngine(db.ruleDao());
    }

    @After
    public void tearDown() {
        db.close();
    }

    private void assertRule(Verdict verdict, String reason, String sender, String body) {
        RuleMatch match = engine.match(sender, body);
        assertEquals(sender + " / " + body, verdict, match == null ? null : match.verdict);
        assertEquals(reason, match.reason);
        assertEquals("--", match.score);
    }

    @Test
    public void senderBlocklistBeatsKeywordAllowlistAndPromoSuffix() {
        db.ruleDao().insert(new SenderBlock("hdfcbk"));
        db.ruleDao().insert(new KeywordBlock("lottery"));
        assertRule(Verdict.SCAM, RuleEngine.SENDER_BLOCKED, "VM-HDFCBK-P", "lottery");
    }

    @Test
    public void keywordBlocklistBeatsAllowlistAndPromoSuffix() {
        db.ruleDao().insert(new KeywordBlock("Lottery"));
        assertRule(Verdict.SCAM, RuleEngine.KEYWORD_BLOCKED + "Lottery",
                "VM-HDFCBK-P", "You won the LOTTERYS draw");
    }

    @Test
    public void blankKeywordMatchesNothing() {
        db.ruleDao().insert(new KeywordBlock("  "));
        assertNull(engine.match("+919812001122", "hello there"));
    }

    @Test
    public void blockedPhoneNumberIgnoresFormatting() {
        db.ruleDao().insert(new SenderBlock("+91 98120-01122"));
        assertRule(Verdict.SCAM, RuleEngine.SENDER_BLOCKED, "+919812001122", "hi");
    }

    @Test
    public void seededBankSenderIsAllowedWithoutSetup() {
        String otp = "482913 is your OTP. Do not share it.";
        assertRule(Verdict.SAFE, RuleEngine.SENDER_ALLOWED, "VM-HDFCBK-S", otp);
        assertRule(Verdict.SAFE, RuleEngine.SENDER_ALLOWED, "AD-SBIINB", otp);
        assertRule(Verdict.SAFE, RuleEngine.SENDER_ALLOWED, "icicib", otp);
    }

    @Test
    public void allowlistNeverAllowsAMessageWithALink() {
        assertNull(engine.match("VM-HDFCBK-S", "482913 is your OTP. Verify at http://hdfc-kyc.xyz"));
        assertNull(engine.match("VM-HDFCBK-S", "OTP 482913. hdfc-kyc.online/v"));
    }

    @Test
    public void linkedMessageFromAllowedSenderStillFallsToPromoSuffix() {
        assertRule(Verdict.PROMO, RuleEngine.PROMO_HEADER, "VM-HDFCBK-P", "Loan offers at hdfcbank.com");
    }

    @Test
    public void bankAllowlistDoesNotCoverPromotionalHeaders() {
        assertRule(Verdict.PROMO, RuleEngine.PROMO_HEADER, "VM-HDFCBK-P", "Loan offers for you");
        assertRule(Verdict.PROMO, RuleEngine.PROMO_HEADER, "vm-hdfcbk-p", "482913 is your OTP");
        for (String sender : new String[]{"VM-HDFCBK-S", "VM-HDFCBK-T", "VM-HDFCBK-G", "VM-HDFCBK"}) {
            assertRule(Verdict.SAFE, RuleEngine.SENDER_ALLOWED, sender, "Loan offers for you");
        }
    }

    @Test
    public void theWordOtpAloneAllowsNothing() {
        assertNull(engine.match("+919812001122", "OTP"));
        assertNull(engine.match("VM-UNKNWN-S", "Your OTP is 482913"));
    }

    @Test
    public void promoSuffixAppliesOnlyToDltShapedHeaders() {
        assertRule(Verdict.PROMO, RuleEngine.PROMO_HEADER, "VM-SHOPIT-P", "Big sale");
        assertRule(Verdict.PROMO, RuleEngine.PROMO_HEADER, "ad-123456-p", "Big sale");
        String[] others = {"VM-SHOPIT-T", "VM-SHOPIT-S", "VM-SHOPIT-G", "VM-SHOPIT", "SHOPIT-P",
                "+919812001122-P", "98-120011-P", "9812001122", null};
        for (String sender : others) {
            assertNull(sender, engine.match(sender, "Big sale"));
        }
    }
}
