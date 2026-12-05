package com.biharibazaar.api.report.repository;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DeclaredValueTest {

    @Test
    void matchesTheCommercialInvoiceSplitOfALine() {
        // 10.00 for three units: 3.34 + 3.33 + 3.33
        assertThat(ReportQueries.declaredValue(1000, 400, 3, 3)).isEqualTo(1000);
        assertThat(ReportQueries.declaredValue(1000, 400, 3, 1)).isEqualTo(334);
        assertThat(ReportQueries.declaredValue(1000, 400, 3, 2)).isEqualTo(667);
    }

    @Test
    void freeGoodsAreDeclaredAtTheirPrice() {
        assertThat(ReportQueries.declaredValue(0, 1299, 2, 2)).isEqualTo(2598);
    }
}
