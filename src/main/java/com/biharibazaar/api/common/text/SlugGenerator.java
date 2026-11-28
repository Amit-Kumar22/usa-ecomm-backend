package com.biharibazaar.api.common.text;

import com.ibm.icu.text.Transliterator;

import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * URL slugs that survive any script: text is transliterated to Latin ASCII with ICU
 * ({@code "ठेकुआ"} becomes {@code "thekua"}, {@code "Crème brûlée"} becomes {@code "creme-brulee"}),
 * lower-cased, and reduced to {@code [a-z0-9-]}. Uniqueness is resolved with numeric suffixes.
 */
public final class SlugGenerator {

    public static final Pattern VALID_SLUG = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    public static final int MAX_LENGTH = 80;

    private static final Transliterator TO_ASCII =
            Transliterator.getInstance("Any-Latin; Latin-ASCII; [\\u0080-\\uffff] Remove");
    /** Apostrophes and modifier letters transliteration uses as syllable separators ("theku'a"). */
    private static final Pattern APOSTROPHES = Pattern.compile("['\u2019\u02BC\u02B9\u02BB]");
    private static final Pattern NON_ALPHANUMERIC = Pattern.compile("[^a-z0-9]+");
    private static final Pattern EDGE_DASHES = Pattern.compile("(^-+)|(-+$)");

    private SlugGenerator() {
    }

    /**
     * @return the slug form of {@code text}, or {@code fallback} when nothing usable remains
     */
    public static String slugify(String text, String fallback) {
        String ascii = text == null ? "" : APOSTROPHES.matcher(transliterate(text)).replaceAll("");
        String slug = NON_ALPHANUMERIC.matcher(ascii.toLowerCase(Locale.ROOT)).replaceAll("-");
        slug = EDGE_DASHES.matcher(slug).replaceAll("");
        if (slug.length() > MAX_LENGTH) {
            slug = EDGE_DASHES.matcher(slug.substring(0, MAX_LENGTH)).replaceAll("");
        }
        return slug.isEmpty() ? fallback : slug;
    }

    /**
     * Returns {@code base}, or {@code base-2}, {@code base-3}, ... — the first candidate not taken.
     */
    public static String unique(String base, Predicate<String> taken) {
        if (!taken.test(base)) {
            return base;
        }
        for (int suffix = 2; ; suffix++) {
            String tail = "-" + suffix;
            String stem = base.length() + tail.length() > MAX_LENGTH ? base.substring(0, MAX_LENGTH - tail.length()) : base;
            String candidate = EDGE_DASHES.matcher(stem).replaceAll("") + tail;
            if (!taken.test(candidate)) {
                return candidate;
            }
        }
    }

    public static boolean isValid(String slug) {
        return slug != null && slug.length() <= MAX_LENGTH && VALID_SLUG.matcher(slug).matches();
    }

    private static synchronized String transliterate(String text) {
        return TO_ASCII.transliterate(text);
    }
}
