package com.biharibazaar.api.inventory.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.inventory.dto.AdjustmentDecisionRequest;
import com.biharibazaar.api.inventory.domain.AdjustmentStatus;
import com.biharibazaar.api.inventory.dto.AdjustmentResponse;
import com.biharibazaar.api.inventory.dto.BatchFilter;
import com.biharibazaar.api.inventory.dto.BatchResponse;
import com.biharibazaar.api.inventory.dto.MovementFilter;
import com.biharibazaar.api.inventory.dto.MovementResponse;
import com.biharibazaar.api.inventory.dto.StockSummaryResponse;
import com.biharibazaar.api.inventory.dto.ThresholdRequest;
import com.biharibazaar.api.inventory.dto.WarehouseRequest;
import com.biharibazaar.api.inventory.dto.WarehouseResponse;
import org.springframework.data.domain.Pageable;

import java.io.Writer;
import java.util.List;

/**
 * Inventory dashboard, ledger and approvals (ADMIN, SUPER_ADMIN).
 */
public interface InventoryAdminService {

    PageResponse<StockSummaryResponse> stockBySku(String q, boolean lowStockOnly, int page, int size);

    PageResponse<BatchResponse> batches(BatchFilter filter, Pageable pageable);

    PageResponse<BatchResponse> nearExpiry(Integer days, int page, int size);

    PageResponse<MovementResponse> movements(MovementFilter filter, Pageable pageable);

    void exportStock(Writer writer);

    void exportMovements(MovementFilter filter, Writer writer);

    PageResponse<AdjustmentResponse> adjustments(AdjustmentStatus status, Pageable pageable);

    AdjustmentResponse approveAdjustment(String adjustmentId, AdjustmentDecisionRequest request);

    AdjustmentResponse rejectAdjustment(String adjustmentId, AdjustmentDecisionRequest request);

    StockSummaryResponse setLowStockThreshold(String variantId, ThresholdRequest request);

    List<WarehouseResponse> warehouses();

    WarehouseResponse createWarehouse(WarehouseRequest request);

    WarehouseResponse updateWarehouse(String warehouseId, WarehouseRequest request);

    /**
     * Internal: totals for one variant (used by the warehouse lookup).
     */
    StockSummaryResponse summaryForVariant(VariantDirectory.VariantInfo variant);
}
