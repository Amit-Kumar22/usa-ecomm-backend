package com.biharibazaar.api.returns.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

@Schema(name = "ReturnSettingsRequest")
public record ReturnSettingsRequest(
        @Schema(description = "Customers can ask for returns") @NotNull Boolean enabled,
        @Schema(description = "Days after delivery", example = "14") @NotNull @Min(1) @Max(365) Integer windowDays,
        @Schema(description = "Clothing can be returned") @NotNull Boolean apparelReturnable,
        @Schema(description = "Food can be returned") @NotNull Boolean foodReturnable,
        @Schema(description = "The customer pays for the return parcel") @NotNull Boolean customerPaysReturnShipping,
        @Schema(description = "Taken off the refund when the customer pays and we send a label", example = "8.00")
        @NotNull @DecimalMin("0.00") @Digits(integer = 6, fraction = 2) BigDecimal returnShippingFee,
        @Schema(description = "Percent of the items' value kept", example = "0") @NotNull @DecimalMin("0")
        @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal restockingFeePercent,
        @Schema(description = "Customers can choose store credit instead of PayPal") @NotNull Boolean storeCreditAllowed,
        @Schema(description = "Shown on the return page") @Size(max = 2000) String instructions
) {
}
