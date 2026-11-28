package com.biharibazaar.api.inventory.domain;

/**
 * What caused a stock movement; {@code reference_id} holds that document's public id or number.
 */
public enum ReferenceType {
    GOODS_RECEIPT,
    QUALITY_CHECK,
    ORDER,
    ADJUSTMENT,
    WRITE_OFF,
    SYSTEM
}
