package com.riteshsirpor.scamstop.rules;

import com.riteshsirpor.scamstop.data.RuleDao;
import com.riteshsirpor.scamstop.data.Verdict;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Stage 1: deterministic rules from Room. First match wins. */
public final class RuleEngine {

    public static final String SENDER_BLOCKED = "Sender is on your blocklist";
    public static final String KEYWORD_BLOCKED = "Contains blocked keyword: ";
    public static final String SENDER_ALLOWED = "Trusted bank/OTP sender, no link";
    public static final String PROMO_HEADER = "Promotional sender header (-P)";

    /** DLT header: operator/circle prefix, 6-character entity code, optional type suffix. */
    private static final Pattern DLT = Pattern.compile("[A-Z]{2}-([A-Z0-9]{6})(?:-([PTSG]))?");
    private static final Pattern PHONE = Pattern.compile("\\+?[0-9 ()-]+");

    private final RuleDao rules;

    public RuleEngine(RuleDao rules) {
        this.rules = rules;
    }

    /** Returns null when no rule decides and the classifier has to. */
    public RuleMatch match(String sender, String body) {
        String from = normalize(sender);

        if (listed(rules.blockedSenders(), from)) {
            return new RuleMatch(Verdict.SCAM, SENDER_BLOCKED);
        }
        String text = body.toLowerCase(Locale.ROOT);
        for (String keyword : rules.blockedKeywords()) {
            String needle = keyword.trim().toLowerCase(Locale.ROOT);
            if (!needle.isEmpty() && text.contains(needle)) {
                return new RuleMatch(Verdict.SCAM, KEYWORD_BLOCKED + keyword);
            }
        }
        // A trusted sender's own marketing (-P) is still marketing, so it skips the allowlist.
        if (!"P".equals(suffix(from)) && listed(rules.allowedSenders(), from)
                && !Links.contains(body)) {
            return new RuleMatch(Verdict.SAFE, SENDER_ALLOWED);
        }
        if ("P".equals(suffix(from))) {
            return new RuleMatch(Verdict.PROMO, PROMO_HEADER);
        }
        return null;
    }

    /** A classifier PROMO is treated as SAFE for link-free -T, -S and -G headers. */
    public static boolean downgradesPromo(String sender, String body) {
        String suffix = suffix(normalize(sender));
        return suffix != null && !"P".equals(suffix) && !Links.contains(body);
    }

    /** True if an entry names this exact sender or the entity code inside its DLT header. */
    private static boolean listed(List<String> entries, String from) {
        Matcher header = DLT.matcher(from);
        String entity = header.matches() ? header.group(1) : null;
        for (String entry : entries) {
            String wanted = normalize(entry);
            if (!wanted.isEmpty() && (wanted.equals(from) || wanted.equals(entity))) {
                return true;
            }
        }
        return false;
    }

    private static String suffix(String from) {
        Matcher header = DLT.matcher(from);
        return header.matches() ? header.group(2) : null;
    }

    private static String normalize(String sender) {
        if (sender == null) {
            return "";
        }
        String s = sender.trim().toUpperCase(Locale.ROOT);
        return PHONE.matcher(s).matches() ? s.replaceAll("[ ()-]", "") : s;
    }
}
