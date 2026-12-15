package com.biharibazaar.api.catalog;

import com.biharibazaar.api.catalog.service.SizeOrder;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SizeOrderTest {

    @Test
    void normalizesCommonSpellings() {
        assertThat(SizeOrder.normalize(" xl ")).isEqualTo("XL");
        assertThat(SizeOrder.normalize("2xl")).isEqualTo("XXL");
        assertThat(SizeOrder.normalize("free size")).isEqualTo("Free Size");
        assertThat(SizeOrder.normalize("32")).isEqualTo("32");
    }

    @Test
    void sortsLikeAShop() {
        List<String> sizes = List.of("XL", "Free Size", "38", "S", "XXL", "M", "36", "XS");
        assertThat(sizes.stream().sorted(SizeOrder.COMPARATOR).toList())
                .containsExactly("XS", "S", "M", "XL", "XXL", "36", "38", "Free Size");
    }
}
