package com.biharibazaar.api.catalog.dto;

import com.biharibazaar.api.common.money.Money;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(name = "Money", description = "Amount in minor units plus ISO-4217 currency; amount is the decimal string for display")
public record MoneyResponse(
        @Schema(example = "1299") long amountMinor,
        @Schema(example = "USD") String currency,
        @Schema(example = "12.99") String amount
) {

    public static MoneyResponse of(Money money) {
        return money == null ? null : new MoneyResponse(money.amountMinor(), money.currency(), money.toMajor().toPlainString());
    }
}
