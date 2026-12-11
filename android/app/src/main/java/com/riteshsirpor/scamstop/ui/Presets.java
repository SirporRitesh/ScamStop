package com.riteshsirpor.scamstop.ui;

/** The made-up messages behind the Simulator chips and the Guardian test buttons. */
public final class Presets {

    public static final class Preset {
        public final String sender;
        public final String body;

        Preset(String sender, String body) {
            this.sender = sender;
            this.body = body;
        }
    }

    /** Model decides: SCAM. */
    public static final Preset KYC_PHISHING = new Preset("+919812001122",
            "Dear customer your SBI account will be blocked today. "
                    + "Update KYC at http://sbi-kyc-update.xyz/verify and share OTP");

    /** Rule decides: the -P header is promotional. */
    public static final Preset DLT_PROMO = new Preset("VM-SHOPIT-P",
            "Weekend sale: flat 50% off on all shoes. Visit your nearest store.");

    /** Rule decides: seeded bank sender, no link. */
    public static final Preset BANK_OTP = new Preset("VM-HDFCBK-S",
            "482913 is your OTP for a transaction of Rs 2,500. Do not share it with anyone.");

    /** The link switches the allowlist off, so the model decides: SCAM. */
    public static final Preset BANK_OTP_PHISHING = new Preset("VM-HDFCBK-S",
            "482913 is your OTP. Your account will be blocked, "
                    + "verify now at http://hdfc-kyc-secure.xyz/login");

    /** Model decides: SAFE. */
    public static final Preset NORMAL_CHAT = new Preset("+919812007788",
            "Hey, are we still meeting for dinner at 8 tonight?");

    private Presets() {
    }
}
