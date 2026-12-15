package com.biharibazaar.api.catalog.service;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Orders clothing sizes the way shoppers expect: letter sizes (XS to 5XL), then numeric sizes
 * (28, 30, 32 ...), then free size, then anything else alphabetically.
 */
public final class SizeOrder {

    private static final List<String> LETTERS = List.of("XXXS", "XXS", "XS", "S", "M", "L", "XL", "XXL", "3XL", "4XL",
            "5XL", "6XL");
    private static final Pattern NUMBER = Pattern.compile("^\\d{1,3}(\\.\\d)?$");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    public static final Comparator<String> COMPARATOR = Comparator.comparingInt(SizeOrder::group)
            .thenComparingDouble(SizeOrder::rank)
            .thenComparing(size -> size.toLowerCase(Locale.ROOT));

    private SizeOrder() {
    }

    /**
     * Trims and collapses spaces; letter sizes are upper-cased (m becomes M, 2xl becomes XXL).
     */
    public static String normalize(String size) {
        String clean = SPACES.matcher(size.strip()).replaceAll(" ");
        String upper = clean.toUpperCase(Locale.ROOT);
        if (upper.equals("2XL")) {
            return "XXL";
        }
        if (upper.equals("2XS")) {
            return "XXS";
        }
        if (LETTERS.contains(upper)) {
            return upper;
        }
        if (upper.equals("FREE SIZE") || upper.equals("FREESIZE") || upper.equals("FREE")) {
            return "Free Size";
        }
        return clean;
    }

    private static int group(String size) {
        String upper = size.toUpperCase(Locale.ROOT);
        if (LETTERS.contains(upper)) {
            return 0;
        }
        if (NUMBER.matcher(size).matches()) {
            return 1;
        }
        return upper.equals("FREE SIZE") ? 2 : 3;
    }

    private static double rank(String size) {
        String upper = size.toUpperCase(Locale.ROOT);
        int letter = LETTERS.indexOf(upper);
        if (letter >= 0) {
            return letter;
        }
        return NUMBER.matcher(size).matches() ? Double.parseDouble(size) : 0;
    }
}
