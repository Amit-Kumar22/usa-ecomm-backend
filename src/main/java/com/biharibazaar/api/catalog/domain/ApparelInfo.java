package com.biharibazaar.api.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Clothing details of an {@link ProductType#APPAREL} product. Empty for food.
 */
@Getter
@Embeddable
public class ApparelInfo {

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "gender", length = 16)
    private Gender gender;

    @Column(name = "fabric", length = 80)
    private String fabric;

    @Column(name = "fabric_composition", length = 200)
    private String fabricComposition;

    @Column(name = "work_type", length = 120)
    private String workType;

    @Column(name = "set_contents", length = 200)
    private String setContents;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "stitch_type", length = 16)
    private StitchType stitchType;

    @Column(name = "care_instructions", length = 500)
    private String careInstructions;

    /** JSON written by {@code SizeCharts}. */
    @Column(name = "size_chart", columnDefinition = "TEXT")
    private String sizeChart;

    protected ApparelInfo() {
        // Required by JPA.
    }

    public ApparelInfo(Gender gender, String fabric, String fabricComposition, String workType, String setContents,
                       StitchType stitchType, String careInstructions, String sizeChart) {
        this.gender = gender;
        this.fabric = fabric;
        this.fabricComposition = fabricComposition;
        this.workType = workType;
        this.setContents = setContents;
        this.stitchType = stitchType;
        this.careInstructions = careInstructions;
        this.sizeChart = sizeChart;
    }
}
