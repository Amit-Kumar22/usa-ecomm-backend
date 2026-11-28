package com.biharibazaar.api.catalog.csv;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ProductCsvFormulaTest {

    @Test
    void neutralisesSpreadsheetFormulasAndRestoresThem() {
        for (String dangerous : new String[]{"=1+1", "+SUM(A1)", "-2+3", "@cmd", "\tx"}) {
            String exported = ProductCsvServiceImpl.neutralizeFormula(dangerous);
            assertThat(exported).isEqualTo("'" + dangerous);
            assertThat(ProductCsvServiceImpl.restoreFormula(exported)).isEqualTo(dangerous);
        }
        assertThat(ProductCsvServiceImpl.neutralizeFormula("Thekua")).isEqualTo("Thekua");
        assertThat(ProductCsvServiceImpl.restoreFormula("'quoted")).isEqualTo("'quoted");
    }
}
