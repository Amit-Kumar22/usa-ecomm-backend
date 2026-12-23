package com.biharibazaar.api.giftcard.service;

import com.biharibazaar.api.common.crypto.Sha256;

import java.security.SecureRandom;
import java.util.Locale;

/**
 * Codes look like ABCD-EFGH-JKLM-NPQR: 16 characters without look-alikes (about 80 bits).
 */
final class GiftCardCodes {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private GiftCardCodes() {
    }

    static String generate() {
        StringBuilder code = new StringBuilder(19);
        for (int i = 0; i < 16; i++) {
            if (i > 0 && i % 4 == 0) {
                code.append('-');
            }
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    /** Spaces, dashes and case do not matter. */
    static String normalize(String code) {
        return code.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
    }

    static String hash(String code) {
        return Sha256.hex(normalize(code));
    }

    static String last4(String code) {
        String normalized = normalize(code);
        return normalized.substring(normalized.length() - 4);
    }
}
