package com.biharibazaar.api.catalog;

import com.biharibazaar.api.catalog.search.FulltextQuery;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FulltextQueryTest {

    @Test
    void turnsWordsIntoRequiredPrefixTerms() {
        assertThat(FulltextQuery.booleanExpression("Gaya Thek")).contains("+gaya* +thek*");
    }

    @Test
    void stripsBooleanOperatorsFromUserInput() {
        assertThat(FulltextQuery.booleanExpression("-sattu +\"chana\" (makhana)* ~x <y> @3"))
                .contains("+sattu* +chana* +makhana*");
    }

    @Test
    void dropsShortWordsStopwordsAndDuplicates() {
        assertThat(FulltextQuery.booleanExpression("the dal of bihar bihar")).contains("+dal* +bihar*");
        assertThat(FulltextQuery.booleanExpression("dal")).contains("+dal*");
        assertThat(FulltextQuery.booleanExpression("of to")).isEmpty();
        assertThat(FulltextQuery.booleanExpression("   ")).isEmpty();
    }

    @Test
    void keepsNonLatinWords() {
        assertThat(FulltextQuery.booleanExpression("ठेकुआ")).contains("+ठेकुआ*");
    }

    @Test
    void likePatternEscapesWildcards() {
        assertThat(FulltextQuery.likePattern(" 50%_x ")).isEqualTo("%50\\%\\_x%");
    }
}
