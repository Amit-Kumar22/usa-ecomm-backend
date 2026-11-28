package com.biharibazaar.api.catalog.search;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Converts free text into a safe MySQL boolean-mode expression: every usable word becomes a required
 * prefix term ({@code "gaya thek"} becomes {@code "+gaya* +thek*"}), so results narrow as the user types.
 * Operators in user input are stripped. Words shorter than InnoDB's minimum token size (3) and InnoDB
 * stopwords are dropped because they can never match.
 */
public final class FulltextQuery {

    static final int MIN_TOKEN_LENGTH = 3;
    static final int MAX_TERMS = 8;

    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{M}\\p{N}]+");
    private static final Set<String> INNODB_STOPWORDS = Set.of(
            "about", "are", "com", "for", "from", "how", "that", "the", "this", "was", "what", "when", "where",
            "who", "will", "with", "und", "www");

    private FulltextQuery() {
    }

    /**
     * @return the boolean-mode expression, or empty when no term is searchable
     */
    public static Optional<String> booleanExpression(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        Set<String> terms = Arrays.stream(NON_WORD.split(raw.toLowerCase(Locale.ROOT)))
                .filter(term -> term.length() >= MIN_TOKEN_LENGTH)
                .filter(term -> !INNODB_STOPWORDS.contains(term))
                .limit(MAX_TERMS)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (terms.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(terms.stream().map(term -> "+" + term + "*").collect(Collectors.joining(" ")));
    }

    /**
     * LIKE pattern for queries with no full-text term (e.g. "dal"), matched against product names.
     */
    public static String likePattern(String raw) {
        String escaped = raw.strip().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
