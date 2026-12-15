package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.text.SlugGenerator;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Normalisation and validation shared by the admin API and CSV import.
 */
public final class CatalogRules {

    private static final Pattern TAG = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private CatalogRules() {
    }

    /**
     * Uses the requested slug when given (must be valid and free), otherwise keeps {@code currentSlug},
     * otherwise generates a unique slug from {@code name}.
     */
    public static String resolveSlug(String requested, String name, String currentSlug, Predicate<String> taken,
                                     String fallback) {
        if (requested != null && !requested.isBlank()) {
            String slug = requested.strip().toLowerCase(Locale.ROOT);
            if (!SlugGenerator.isValid(slug)) {
                throw ValidationException.ofField("slug",
                        "must be lower-case letters, digits and single dashes, at most " + SlugGenerator.MAX_LENGTH
                                + " characters", "Slug");
            }
            if (!slug.equals(currentSlug) && taken.test(slug)) {
                throw new ConflictException(ErrorCode.SLUG_ALREADY_EXISTS, "The slug '" + slug + "' is already in use.");
            }
            return slug;
        }
        if (currentSlug != null) {
            return currentSlug;
        }
        return SlugGenerator.unique(SlugGenerator.slugify(name, fallback), taken);
    }

    /**
     * Lower-cases tags and turns inner whitespace into dashes ("Chhath Puja" becomes "chhath-puja").
     */
    public static Set<String> normalizeTags(Collection<String> raw) {
        Set<String> tags = new TreeSet<>();
        if (raw == null) {
            return tags;
        }
        for (String value : raw) {
            if (value == null || value.isBlank()) {
                continue;
            }
            String tag = WHITESPACE.matcher(value.strip().toLowerCase(Locale.ROOT)).replaceAll("-");
            if (!TAG.matcher(tag).matches() || tag.length() > 40) {
                throw ValidationException.ofField("tags", "Tag '" + value + "' may contain only letters, digits, "
                        + "spaces and dashes (max 40 characters)", "Tag");
            }
            tags.add(tag);
        }
        return tags;
    }

    /**
     * HS codes are stored as digits only ("1905.90" becomes "190590").
     */
    public static String normalizeHsCode(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String digits = raw.replace(".", "").strip();
        if (!digits.matches("^\\d{6}(\\d{2}){0,2}$")) {
            throw ValidationException.ofField("hsCode", "must be a 6, 8 or 10 digit HS code", "HsCode");
        }
        return digits;
    }

    /**
     * Food is classified in HS chapters 01 to 24.
     */
    public static boolean isFoodHsCode(String digits) {
        return Integer.parseInt(digits.substring(0, 2)) <= 24;
    }

    public static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    public static void throwIfAny(List<FieldErrorItem> errors) {
        if (!errors.isEmpty()) {
            throw new ValidationException("One or more fields are invalid.", errors);
        }
    }
}
