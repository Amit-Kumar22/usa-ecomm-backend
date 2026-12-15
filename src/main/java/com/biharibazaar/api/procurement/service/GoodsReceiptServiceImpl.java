package com.biharibazaar.api.procurement.service;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.sequence.DocumentNumberService;
import com.biharibazaar.api.inventory.domain.StockBatch;
import com.biharibazaar.api.inventory.service.InventoryViews;
import com.biharibazaar.api.inventory.service.StockBatchService;
import com.biharibazaar.api.procurement.domain.GoodsReceipt;
import com.biharibazaar.api.procurement.domain.PurchaseOrder;
import com.biharibazaar.api.procurement.domain.PurchaseOrderItem;
import com.biharibazaar.api.procurement.dto.GoodsReceiptRequest;
import com.biharibazaar.api.procurement.dto.GoodsReceiptResponse;
import com.biharibazaar.api.procurement.repository.GoodsReceiptRepository;
import com.biharibazaar.api.procurement.repository.PurchaseOrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('WAREHOUSE_STAFF','ADMIN','SUPER_ADMIN')")
public class GoodsReceiptServiceImpl implements GoodsReceiptService {

    private final PurchaseOrderRepository purchaseOrderRepository;
    private final GoodsReceiptRepository receiptRepository;
    private final StockBatchService batchService;
    private final DocumentNumberService documentNumbers;
    private final InventoryViews views;
    private final Clock clock;

    @Override
    @Transactional
    public GoodsReceiptResponse receive(GoodsReceiptRequest request) {
        PurchaseOrder po = purchaseOrderRepository.findByPublicIdForUpdate(request.purchaseOrderId())
                .orElseThrow(() -> NotFoundException.of("Purchase order", request.purchaseOrderId()));
        if (!po.canReceive()) {
            throw new BusinessRuleException("Goods can only be received against SENT or PARTIALLY_RECEIVED purchase orders; "
                    + po.getPoNumber() + " is " + po.getStatus() + ".");
        }
        Map<String, PurchaseOrderItem> items = po.getItems().stream()
                .collect(Collectors.toMap(PurchaseOrderItem::getPublicId, Function.identity()));
        validate(request, items);

        Instant now = Instant.now(clock);
        GoodsReceipt receipt = receiptRepository.save(new GoodsReceipt(documentNumbers.next(
                DocumentNumberService.DocumentType.GOODS_RECEIPT), po, now, request.notes()));
        List<StockBatch> batches = new ArrayList<>();
        for (GoodsReceiptRequest.Line line : request.lines()) {
            PurchaseOrderItem item = items.get(line.purchaseOrderItemId());
            item.receive(line.quantity());
            batches.add(batchService.receive(po.getWarehouse(), item.getVariant().getId(), new StockBatch.Receipt(
                    po.getSupplier().getId(), receipt.getId(), item.getId(), line.batchNo().strip(),
                    line.manufacturingDate(), line.expiryDate(), line.quantity(), item.getUnitCostMinor()),
                    receipt.getGrnNumber()));
        }
        po.refreshReceiptStatus();
        log.info("{} received against {} ({} batch(es)); PO now {}", receipt.getGrnNumber(), po.getPoNumber(),
                batches.size(), po.getStatus());
        return new GoodsReceiptResponse(receipt.getPublicId(), receipt.getGrnNumber(), po.getPublicId(), po.getPoNumber(),
                po.getStatus(), receipt.getReceivedAt(), receipt.getNotes(), views.batches(batches));
    }

    private static void validate(GoodsReceiptRequest request, Map<String, PurchaseOrderItem> items) {
        List<FieldErrorItem> errors = new ArrayList<>();
        Map<String, Integer> totals = new HashMap<>();
        for (int i = 0; i < request.lines().size(); i++) {
            GoodsReceiptRequest.Line line = request.lines().get(i);
            String prefix = "lines[" + i + "].";
            PurchaseOrderItem item = items.get(line.purchaseOrderItemId());
            if (item == null) {
                errors.add(new FieldErrorItem(prefix + "purchaseOrderItemId", "is not an item of this purchase order", "Exists"));
                continue;
            }
            int total = totals.merge(line.purchaseOrderItemId(), line.quantity(), Integer::sum);
            if (total > item.remaining()) {
                errors.add(new FieldErrorItem(prefix + "quantity", "exceeds the " + item.remaining()
                        + " unit(s) still outstanding for " + item.getVariant().getSku(), "OverReceipt"));
            }
            if (line.expiryDate() == null && !item.getVariant().getProduct().isApparel()) {
                errors.add(new FieldErrorItem(prefix + "expiryDate", "is required for food", "Required"));
            }
            if (line.manufacturingDate() != null && line.expiryDate() != null
                    && line.manufacturingDate().isAfter(line.expiryDate())) {
                errors.add(new FieldErrorItem(prefix + "manufacturingDate", "must not be after the expiry date", "Dates"));
            }
        }
        if (!errors.isEmpty()) {
            throw new ValidationException("The goods receipt is not valid.", errors);
        }
    }
}
