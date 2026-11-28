package com.biharibazaar.api.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.Getter;

/**
 * Per-serving values for the US FDA Nutrition Facts panel. Masses are in milligrams so that values
 * such as 1.5 g (1500 mg) are exact.
 */
@Getter
@Embeddable
public class NutritionFacts {

    @Column(name = "serving_size", length = 64)
    private String servingSize;

    @Column(name = "servings_per_container", length = 32)
    private String servingsPerContainer;

    @Column(name = "calories_kcal")
    private Integer caloriesKcal;

    @Column(name = "total_fat_mg")
    private Integer totalFatMg;

    @Column(name = "saturated_fat_mg")
    private Integer saturatedFatMg;

    @Column(name = "trans_fat_mg")
    private Integer transFatMg;

    @Column(name = "cholesterol_mg")
    private Integer cholesterolMg;

    @Column(name = "sodium_mg")
    private Integer sodiumMg;

    @Column(name = "total_carbohydrate_mg")
    private Integer totalCarbohydrateMg;

    @Column(name = "dietary_fiber_mg")
    private Integer dietaryFiberMg;

    @Column(name = "total_sugars_mg")
    private Integer totalSugarsMg;

    @Column(name = "added_sugars_mg")
    private Integer addedSugarsMg;

    @Column(name = "protein_mg")
    private Integer proteinMg;

    protected NutritionFacts() {
        // Required by JPA.
    }

    @SuppressWarnings("java:S107")
    public NutritionFacts(String servingSize, String servingsPerContainer, Integer caloriesKcal, Integer totalFatMg,
                          Integer saturatedFatMg, Integer transFatMg, Integer cholesterolMg, Integer sodiumMg,
                          Integer totalCarbohydrateMg, Integer dietaryFiberMg, Integer totalSugarsMg,
                          Integer addedSugarsMg, Integer proteinMg) {
        this.servingSize = servingSize;
        this.servingsPerContainer = servingsPerContainer;
        this.caloriesKcal = caloriesKcal;
        this.totalFatMg = totalFatMg;
        this.saturatedFatMg = saturatedFatMg;
        this.transFatMg = transFatMg;
        this.cholesterolMg = cholesterolMg;
        this.sodiumMg = sodiumMg;
        this.totalCarbohydrateMg = totalCarbohydrateMg;
        this.dietaryFiberMg = dietaryFiberMg;
        this.totalSugarsMg = totalSugarsMg;
        this.addedSugarsMg = addedSugarsMg;
        this.proteinMg = proteinMg;
    }

    /**
     * Every value the FDA panel requires is present.
     */
    public boolean isComplete() {
        return servingSize != null && !servingSize.isBlank() && servingsPerContainer != null
                && caloriesKcal != null && totalFatMg != null && saturatedFatMg != null && transFatMg != null
                && cholesterolMg != null && sodiumMg != null && totalCarbohydrateMg != null && dietaryFiberMg != null
                && totalSugarsMg != null && addedSugarsMg != null && proteinMg != null;
    }
}
