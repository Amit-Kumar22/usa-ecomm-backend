package com.biharibazaar.api.review.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ReviewViewsTest {

    @Test
    void onlyFirstNameAndLastInitialArePublished() {
        assertThat(ReviewViews.authorName("Asha Kumari")).isEqualTo("Asha K.");
        assertThat(ReviewViews.authorName("  Ravi  prasad   singh ")).isEqualTo("Ravi S.");
        assertThat(ReviewViews.authorName("Asha")).isEqualTo("Asha");
        assertThat(ReviewViews.authorName(" ")).isEqualTo("Customer");
        assertThat(ReviewViews.authorName(null)).isEqualTo("Customer");
    }
}
