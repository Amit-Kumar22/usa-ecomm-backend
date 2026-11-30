package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.common.money.Money;

import java.math.BigDecimal;
import java.util.List;

/**
 * Estimates what it costs to import an order into the USA. Orders ship DDP, so the customer pays this
 * at checkout and nothing on delivery.
 */
public interface DutyCalculator {

    Assessment assess(List<Goods> goods);

    /**
     * @param value customs value of the whole line in USD
     */
    record Goods(String hsCode, Money value) {
    }

    record LineDuty(BigDecimal ratePercent, Money duty) {
    }

    /**
     * @param perLine in the order of the goods given
     */
    record Assessment(List<LineDuty> perLine, Money customsFees) {
    }
}
