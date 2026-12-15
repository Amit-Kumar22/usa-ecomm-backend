package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.dto.SizeChartDto;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Size charts are stored as JSON on the product. This checks what the bean validation cannot and
 * converts between the stored text and the API shape.
 */
public final class SizeCharts {

    private static final ObjectMapper JSON = new ObjectMapper();

    private SizeCharts() {
    }

    /**
     * @return the chart as stored JSON, or {@code null} when there is none
     */
    public static String toJson(SizeChartDto chart, String field) {
        if (chart == null) {
            return null;
        }
        List<FieldErrorItem> errors = new ArrayList<>();
        Set<String> sizes = new HashSet<>();
        for (int i = 0; i < chart.rows().size(); i++) {
            SizeChartDto.Row row = chart.rows().get(i);
            if (row.values().size() != chart.columns().size()) {
                errors.add(new FieldErrorItem(field + ".rows[" + i + "].values",
                        "must have one value per column (" + chart.columns().size() + ")", "Columns"));
            }
            if (!sizes.add(SizeOrder.normalize(row.size()).toLowerCase(Locale.ROOT))) {
                errors.add(new FieldErrorItem(field + ".rows[" + i + "].size", "is listed twice", "Unique"));
            }
        }
        CatalogRules.throwIfAny(errors);
        SizeChartDto clean = new SizeChartDto(chart.unit(), chart.columns().stream().map(String::strip).toList(),
                chart.rows().stream().map(row -> new SizeChartDto.Row(SizeOrder.normalize(row.size()),
                        row.values().stream().map(String::strip).toList())).toList());
        try {
            return JSON.writeValueAsString(clean);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Could not write the size chart", ex);
        }
    }

    public static SizeChartDto fromJson(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return JSON.readValue(json, SizeChartDto.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Stored size chart is not valid JSON", ex);
        }
    }
}
