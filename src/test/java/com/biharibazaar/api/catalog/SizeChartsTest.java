package com.biharibazaar.api.catalog;

import com.biharibazaar.api.catalog.dto.SizeChartDto;
import com.biharibazaar.api.catalog.service.SizeCharts;
import com.biharibazaar.api.common.error.ValidationException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SizeChartsTest {

    @Test
    void roundTripsThroughJson() {
        SizeChartDto chart = new SizeChartDto(SizeChartDto.Unit.IN, List.of("Bust", "Waist"),
                List.of(new SizeChartDto.Row("m", List.of("36", "30")), new SizeChartDto.Row("L", List.of("38", "32"))));

        SizeChartDto back = SizeCharts.fromJson(SizeCharts.toJson(chart, "sizeChart"));

        assertThat(back.unit()).isEqualTo(SizeChartDto.Unit.IN);
        assertThat(back.columns()).containsExactly("Bust", "Waist");
        assertThat(back.rows()).extracting(SizeChartDto.Row::size).containsExactly("M", "L");
        assertThat(SizeCharts.toJson(null, "sizeChart")).isNull();
    }

    @Test
    void rejectsRowsThatDoNotMatchTheColumns() {
        SizeChartDto chart = new SizeChartDto(SizeChartDto.Unit.CM, List.of("Bust", "Waist"),
                List.of(new SizeChartDto.Row("M", List.of("91"))));
        assertThatThrownBy(() -> SizeCharts.toJson(chart, "sizeChart")).isInstanceOf(ValidationException.class);
    }

    @Test
    void rejectsRepeatedSizes() {
        SizeChartDto chart = new SizeChartDto(SizeChartDto.Unit.CM, List.of("Bust"),
                List.of(new SizeChartDto.Row("M", List.of("91")), new SizeChartDto.Row("m", List.of("92"))));
        assertThatThrownBy(() -> SizeCharts.toJson(chart, "sizeChart")).isInstanceOf(ValidationException.class);
    }
}
