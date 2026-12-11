package com.riteshsirpor.scamstop.rules;

import com.riteshsirpor.scamstop.data.Stage;
import com.riteshsirpor.scamstop.data.Verdict;

/** A Stage 1 decision. */
public final class RuleMatch {

    public final Verdict verdict;
    public final Stage stage = Stage.RULE;
    public final String reason;
    /** Rules have no score. */
    public final String score = "--";

    RuleMatch(Verdict verdict, String reason) {
        this.verdict = verdict;
        this.reason = reason;
    }
}
