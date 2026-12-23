package com.biharibazaar.api.returns.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;

@Schema(name = "ReturnSettings")
public record ReturnSettingsResponse(boolean enabled, int windowDays, boolean apparelReturnable, boolean foodReturnable,
                                     boolean customerPaysReturnShipping, MoneyResponse returnShippingFee,
                                     BigDecimal restockingFeePercent, boolean storeCreditAllowed, String instructions) {
}
