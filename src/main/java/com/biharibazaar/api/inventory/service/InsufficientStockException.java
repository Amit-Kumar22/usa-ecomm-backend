package com.biharibazaar.api.inventory.service;

import com.biharibazaar.api.common.error.ApiException;
import com.biharibazaar.api.common.error.ErrorCode;
import lombok.Getter;

/**
 * Not enough sellable stock to reserve a line. Nothing is reserved for the order. Maps to 409.
 */
@Getter
public class InsufficientStockException extends ApiException {

    private final Long variantId;
    private final int requested;
    private final int available;

    public InsufficientStockException(Long variantId, int requested, int available) {
        super(ErrorCode.INSUFFICIENT_STOCK, "Only " + available + " unit(s) available; " + requested + " requested.");
        this.variantId = variantId;
        this.requested = requested;
        this.available = available;
    }
}
