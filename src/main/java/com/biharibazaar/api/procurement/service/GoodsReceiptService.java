package com.biharibazaar.api.procurement.service;

import com.biharibazaar.api.procurement.dto.GoodsReceiptRequest;
import com.biharibazaar.api.procurement.dto.GoodsReceiptResponse;

/**
 * Receiving deliveries at the warehouse (GRN). Each line creates a QC-pending stock batch and updates
 * the purchase order's received quantities and status.
 */
public interface GoodsReceiptService {

    GoodsReceiptResponse receive(GoodsReceiptRequest request);
}
