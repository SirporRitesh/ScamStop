package com.riteshsirpor.scamstop.sms;

import android.content.Intent;
import android.provider.Telephony;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** Builds SMS-DELIVER PDUs, UCS-2 encoded, so the real Android parser runs in tests. */
final class Pdus {

    static Intent smsReceived(byte[]... pdus) {
        Object[] extra = new Object[pdus.length];
        System.arraycopy(pdus, 0, extra, 0, pdus.length);
        return new Intent(Telephony.Sms.Intents.SMS_RECEIVED_ACTION)
                .putExtra("pdus", extra)
                .putExtra("format", "3gpp");
    }

    static byte[] single(String number, String text) {
        return build(number, text, null);
    }

    /** Part {@code index} (from 1) of a concatenated message. */
    static byte[] part(String number, String text, int ref, int total, int index) {
        return build(number, text,
                new byte[]{5, 0, 3, (byte) ref, (byte) total, (byte) index});
    }

    private static byte[] build(String number, String text, byte[] header) {
        String digits = number.replace("+", "");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(0); // no SMSC
        out.write(header == null ? 0x04 : 0x44); // SMS-DELIVER, bit 6 = has header
        out.write(digits.length());
        out.write(0x91); // international number
        for (int i = 0; i < digits.length(); i += 2) {
            int low = Character.digit(digits.charAt(i), 10);
            int high = i + 1 < digits.length() ? Character.digit(digits.charAt(i + 1), 10) : 0xF;
            out.write(high << 4 | low);
        }
        out.write(0); // protocol id
        out.write(0x08); // UCS-2
        for (int i = 0; i < 7; i++) {
            out.write(0); // timestamp
        }
        byte[] data = text.getBytes(StandardCharsets.UTF_16BE);
        out.write(data.length + (header == null ? 0 : header.length));
        if (header != null) {
            out.write(header, 0, header.length);
        }
        out.write(data, 0, data.length);
        return out.toByteArray();
    }
}
