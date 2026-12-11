package com.riteshsirpor.scamstop.rules;

import java.text.Normalizer;
import java.util.regex.Pattern;

/**
 * The URL check behind the allowlist and the PROMO downgrade. Deliberately broader than the
 * model's URL token (Vectorizer must stay in step with training): a false positive only sends
 * a message on to the classifier, a miss would wave a phishing link through.
 */
public final class Links {

    private static final String LABEL = "[\\p{L}\\p{M}\\p{N}-]+";
    private static final String DOMAIN = LABEL + "(?:\\." + LABEL + ")*\\.";

    private static final Pattern LINK = Pattern.compile(
            "[a-z][a-z0-9+.-]*://\\S"
                    + "|www\\."
                    // Bare domain with a common TLD.
                    + "|" + DOMAIN
                    + "(?:com|in|co|net|org|io|me|ly|gl|gd|to|be|am|at|us|uk|ru|cn|ai|sh|ee|su|pw|ws|cc"
                    + "|tk|ml|ga|cf|gq|xyz|info|site|top|live|app|online|shop|click|link|biz|pro|vip"
                    + "|club|work|today|icu|buzz|cyou|rest|fun|space|website|store|tech|help|support"
                    + "|page|dev)(?![\\p{L}\\p{N}])"
                    // Any TLD followed by a path.
                    + "|" + DOMAIN + "[a-z]{2,}/"
                    // IPv4 address.
                    + "|(?<![0-9.])(?:[0-9]{1,3}\\.){3}[0-9]{1,3}(?!\\.?[0-9])",
            Pattern.CASE_INSENSITIVE);

    private Links() {
    }

    public static boolean contains(String text) {
        // NFKC folds look-alikes such as the full-width dot.
        return LINK.matcher(Normalizer.normalize(text, Normalizer.Form.NFKC)).find();
    }
}
