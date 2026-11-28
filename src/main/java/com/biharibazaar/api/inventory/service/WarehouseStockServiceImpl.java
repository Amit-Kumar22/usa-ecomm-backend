package com.biharibazaar.api.inventory.service;

import com.biharibazaar.api.inventory.domain.MovementType;
import com.biharibazaar.api.inventory.domain.StockBatch;
import com.biharibazaar.api.inventory.dto.AdjustmentRequest;
import com.biharibazaar.api.inventory.dto.AdjustmentResponse;
import com.biharibazaar.api.inventory.dto.BatchResponse;
import com.biharibazaar.api.inventory.dto.QcRequest;
import com.biharibazaar.api.inventory.dto.StockLookupResponse;
import com.biharibazaar.api.inventory.dto.StockSummaryResponse;
import com.biharibazaar.api.inventory.dto.WriteOffRequest;
import com.biharibazaar.api.inventory.repository.StockBatchRepository;
import com.biharibazaar.api.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize(WarehouseStockServiceImpl.WAREHOUSE_ROLES)
public class WarehouseStockServiceImpl implements WarehouseStockService {

    static final String WAREHOUSE_ROLES = "hasAnyRole('WAREHOUSE_STAFF','ADMIN','SUPER_ADMIN')";

    private final StockBatchService batchService;
    private final StockBatchRepository batchRepository;
    private final InventoryViews views;
    private final VariantDirectory variants;
    private final InventoryAdminService adminService;

    @Override
    @Transactional
    public BatchResponse recordQc(String batchId, QcRequest request) {
        StockBatch batch = batchService.recordQc(batchId, request.result(), request.notes(), CurrentUser.publicId());
        log.info("Batch {} QC {} by {}", batch.getBatchNo(), request.result(), CurrentUser.publicId());
        return views.batch(batch);
    }

    @Override
    @Transactional
    public BatchResponse writeOff(String batchId, WriteOffRequest request) {
        StockBatch batch = batchService.writeOff(batchId, MovementType.valueOf(request.type()), request.quantity(),
                request.reason());
        return views.batch(batch);
    }

    @Override
    @Transactional
    public AdjustmentResponse requestAdjustment(AdjustmentRequest request) {
        return views.adjustment(batchService.requestAdjustment(request.batchId(), request.quantityDelta(),
                request.reason().strip(), CurrentUser.publicId()));
    }

    @Override
    @Transactional(readOnly = true)
    public StockLookupResponse lookup(String sku, String barcode) {
        VariantDirectory.VariantInfo variant = variants.requireBySkuOrBarcode(sku, barcode);
        StockSummaryResponse summary = adminService.summaryForVariant(variant);
        List<StockBatch> batches = batchRepository.findByVariant(variant.id(), null);
        return new StockLookupResponse(summary, variant.barcode(), views.batches(batches));
    }
}
