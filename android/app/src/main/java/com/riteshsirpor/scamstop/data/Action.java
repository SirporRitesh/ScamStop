package com.riteshsirpor.scamstop.data;

public enum Action {
    ALLOW,
    /** Quarantine and warn loudly (SCAM). */
    QUARANTINE_ALERT,
    /** Quarantine with no alert (PROMO). */
    QUARANTINE_SILENT
}
