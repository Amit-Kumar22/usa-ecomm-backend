package com.biharibazaar.api.common.text;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SlugGeneratorTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Gaya Thekua (500 g)|gaya-thekua-500-g",
            "ठेकुआ|thekua",
            "सत्तू Drink|sattu-drink",
            "Crème Brûlée|creme-brulee",
            "  Litti--Chokha!! Masala  |litti-chokha-masala",
            "Chhath Puja Special – 2026|chhath-puja-special-2026"
    })
    void slugifiesAnyScript(String input, String expected) {
        assertThat(SlugGenerator.slugify(input, "item")).isEqualTo(expected);
    }

    @Test
    void fallsBackWhenNothingRemains() {
        assertThat(SlugGenerator.slugify("!!! ???", "product")).isEqualTo("product");
        assertThat(SlugGenerator.slugify(null, "product")).isEqualTo("product");
    }

    @Test
    void truncatesWithoutTrailingDash() {
        String slug = SlugGenerator.slugify("a".repeat(79) + " b", "x");
        assertThat(slug).hasSizeLessThanOrEqualTo(SlugGenerator.MAX_LENGTH).doesNotEndWith("-");
    }

    @Test
    void uniqueAppendsSmallestFreeSuffix() {
        Set<String> taken = Set.of("thekua", "thekua-2");
        assertThat(SlugGenerator.unique("thekua", taken::contains)).isEqualTo("thekua-3");
        assertThat(SlugGenerator.unique("sattu", taken::contains)).isEqualTo("sattu");
        String longBase = "b".repeat(SlugGenerator.MAX_LENGTH);
        assertThat(SlugGenerator.unique(longBase, s -> s.equals(longBase))).hasSize(SlugGenerator.MAX_LENGTH).endsWith("-2");
    }

    @Test
    void validatesSlugs() {
        assertThat(SlugGenerator.isValid("gaya-thekua-2")).isTrue();
        assertThat(SlugGenerator.isValid("Gaya")).isFalse();
        assertThat(SlugGenerator.isValid("a--b")).isFalse();
        assertThat(SlugGenerator.isValid("-a")).isFalse();
    }
}
