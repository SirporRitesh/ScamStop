package com.riteshsirpor.scamstop.rules;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LinksTest {

    @Test
    public void findsLinks() {
        String[] linked = {
                "verify at http://x.example/a", "HTTPS://BANK.EXAMPLE", "go to www.example",
                "claim at bit.ly/win99", "update KYC at sbi-kyc.xyz now", "visit hdfc-verify.online today",
                "open secure.sbi.CO.IN", "tap amaz0n.shop", "see evil.zz/login",
                "login 192.168.10.4/pay", "visit sbi．xyz now", "visit बैंक.com now",
        };
        for (String text : linked) {
            assertTrue(text, Links.contains(text));
        }
    }

    @Test
    public void ignoresOrdinaryBankText() {
        String[] plain = {
                "482913 is your OTP. Do not share it.",
                "Rs.500.00 debited from a/c XX1234 on 11-12-26. Avl Bal Rs.200.50",
                "INR 40 fee. Call 18001234567. -HDFC Bank",
                "OTP is 123456.Valid for 10 mins",
                "",
        };
        for (String text : plain) {
            assertFalse(text, Links.contains(text));
        }
    }
}
