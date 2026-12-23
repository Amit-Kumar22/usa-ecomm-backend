package com.biharibazaar.api.common.text;

/**
 * Names shown publicly next to reviews and questions.
 */
public final class PublicNames {

    private PublicNames() {
    }

    /**
     * "Asha Kumari" becomes "Asha K."; the full name is never published.
     */
    public static String shortName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "Customer";
        }
        String[] parts = fullName.strip().split("\\s+");
        String first = parts[0].length() > 40 ? parts[0].substring(0, 40) : parts[0];
        if (parts.length == 1) {
            return first;
        }
        return first + " " + parts[parts.length - 1].substring(0, 1).toUpperCase() + ".";
    }
}
