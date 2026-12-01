package com.biharibazaar.api.common.text;

import com.ibm.icu.text.Transliterator;

/**
 * Plain ASCII text for documents whose standard fonts cannot show other scripts ({@code "ठेकुआ"} becomes
 * {@code "thekua"}). Without this, such characters would silently disappear from customs documents.
 */
public final class LatinText {

    private static final Transliterator TO_ASCII =
            Transliterator.getInstance("Any-Latin; Latin-ASCII; [^\\u0020-\\u007e] Remove");

    private LatinText() {
    }

    /**
     * @return an empty string for null
     */
    public static synchronized String of(String text) {
        return text == null ? "" : TO_ASCII.transliterate(text.replaceAll("\\s+", " ")).strip();
    }
}
