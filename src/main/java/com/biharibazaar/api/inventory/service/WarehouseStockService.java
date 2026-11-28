package com.biharibazaar.api.inventory.service;

import com.biharibazaar.api.inventory.dto.AdjustmentRequest;
import com.biharibazaar.api.inventory.dto.AdjustmentResponse;
import com.biharibazaar.api.inventory.dto.BatchResponse;
import com.biharibazaar.api.inventory.dto.QcRequest;
import com.biharibazaar.api.inventory.dto.StockLookupResponse;
import com.biharibazaar.api.inventory.dto.WriteOffRequest;

/**
 * Day-to-day warehouse operations (WAREHOUSE_STAFF, ADMIN, SUPER_ADMIN).
 */
public interface WarehouseStockService {

    BatchResponse recordQc(String batchId, QcRequest request);

    BatchResponse writeOff(String batchId, WriteOffRequest request);

    AdjustmentResponse requestAdjustment(AdjustmentRequest request);

    StockLookupResponse lookup(String sku, String barcode);
}
