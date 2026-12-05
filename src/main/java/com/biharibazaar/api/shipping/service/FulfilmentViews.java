package com.biharibazaar.api.shipping.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.inventory.domain.StockBatch;
import com.biharibazaar.api.inventory.repository.StockBatchRepository;
import com.biharibazaar.api.inventory.service.VariantDirectory;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.service.OrderViews;
import com.biharibazaar.api.shipping.domain.Shipment;
import com.biharibazaar.api.shipping.domain.ShipmentPick;
import com.biharibazaar.api.shipping.dto.WarehouseOrderResponse;
import com.biharibazaar.api.shipping.repository.ShipmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class FulfilmentViews {

    private final ShipmentRepository shipmentRepository;
    private final StockBatchRepository batchRepository;
    private final VariantDirectory variants;
    private final PriorNoticePolicy priorNoticePolicy;

    public WarehouseOrderResponse order(CustomerOrder order) {
        List<Shipment> shipments = shipmentRepository.findByOrderIdOrderByIdAsc(order.getId());
        Shipment shown = shipments.stream().filter(shipment -> shipment.getStatus().isOpen()).findFirst()
                .orElse(shipments.isEmpty() ? null : shipments.getLast());
        return new WarehouseOrderResponse(order.getPublicId(), order.getOrderNumber(), order.getStatus(),
                order.getServiceLevel(), OrderViews.address(order.getShippingAddress()),
                shown == null ? null : shipment(shown));
    }

    /**
     * The pick line that a scan belongs to.
     *
     * @throws BusinessRuleException PICK_MISMATCH when it does not match, or the batch is needed
     */
    public ShipmentPick findPick(Shipment shipment, String code, String batchNo) {
        Map<Long, VariantDirectory.VariantInfo> info = variants(shipment);
        String scanned = code.strip();
        List<ShipmentPick> lines = shipment.getPicks().stream().filter(pick -> {
            VariantDirectory.VariantInfo variant = info.get(pick.getVariantId());
            return variant.sku().equalsIgnoreCase(scanned) || scanned.equals(variant.barcode());
        }).toList();
        if (lines.isEmpty()) {
            throw new BusinessRuleException(ErrorCode.PICK_MISMATCH, "Wrong item: it is not on this pick list.");
        }
        if (batchNo != null && !batchNo.isBlank()) {
            Map<Long, StockBatch> batches = batches(shipment);
            return lines.stream()
                    .filter(pick -> batches.get(pick.getBatchId()).getBatchNo().equalsIgnoreCase(batchNo.strip()))
                    .findFirst()
                    .orElseThrow(() -> new BusinessRuleException(ErrorCode.PICK_MISMATCH,
                            "Wrong batch: take the batch shown on the pick list."));
        }
        if (lines.size() > 1) {
            throw new BusinessRuleException(ErrorCode.PICK_MISMATCH,
                    "This item comes from more than one batch. Scan the batch number too.");
        }
        return lines.getFirst();
    }

    private WarehouseOrderResponse.FulfilmentResponse shipment(Shipment s) {
        Map<Long, VariantDirectory.VariantInfo> info = variants(s);
        Map<Long, StockBatch> batches = batches(s);
        List<WarehouseOrderResponse.Pick> picks = s.getPicks().stream().map(pick -> {
            VariantDirectory.VariantInfo variant = info.get(pick.getVariantId());
            StockBatch batch = batches.get(pick.getBatchId());
            return new WarehouseOrderResponse.Pick(variant.sku(), variant.barcode(), variant.productName(),
                    variant.variantName(), batch.getBatchNo(), batch.getExpiryDate(), pick.getQtyRequired(),
                    pick.getQtyPicked());
        }).toList();
        return new WarehouseOrderResponse.FulfilmentResponse(s.getPublicId(), s.getKind(), s.getStatus(), picks,
                s.isPicked(), s.netWeightG(), s.getBoxName(), s.getLengthMm(), s.getWidthMm(), s.getHeightMm(),
                s.getGrossWeightG(), priorNoticePolicy.isRequired(s), s.getPriorNoticeNumber(), s.getProvider(),
                s.getCarrier(), s.getTrackingNumber(), s.getTrackingUrl(), MoneyResponse.of(s.shippingCost()),
                s.getShippedAt());
    }

    private Map<Long, VariantDirectory.VariantInfo> variants(Shipment shipment) {
        return variants.byIds(shipment.getPicks().stream().map(ShipmentPick::getVariantId).distinct().toList());
    }

    private Map<Long, StockBatch> batches(Shipment shipment) {
        return batchRepository.findAllById(shipment.getPicks().stream().map(ShipmentPick::getBatchId).distinct().toList())
                .stream().collect(Collectors.toMap(StockBatch::getId, Function.identity()));
    }
}
