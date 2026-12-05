package com.biharibazaar.api.shipping.dto;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.order.domain.OrderStatus;
import com.biharibazaar.api.order.dto.ShippingAddressResponse;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import com.biharibazaar.api.shipping.domain.ShipmentKind;
import com.biharibazaar.api.shipping.domain.ShipmentStatus;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@Schema(name = "WarehouseOrder")
public record WarehouseOrderResponse(
        String orderId,
        String orderNumber,
        OrderStatus orderStatus,
        ServiceLevel serviceLevel,
        ShippingAddressResponse shippingAddress,
        @Schema(description = "The open shipment, otherwise the latest; null before picking starts") FulfilmentResponse shipment
) {

    @Schema(name = "Fulfilment")
    public record FulfilmentResponse(
            String shipmentId,
            ShipmentKind kind,
            ShipmentStatus status,
            @Schema(description = "Batches were chosen first-expiry-first-out") List<Pick> picks,
            boolean picked,
            int netWeightG,
            String boxName,
            Integer lengthMm,
            Integer widthMm,
            Integer heightMm,
            Integer grossWeightG,
            boolean priorNoticeRequired,
            String priorNoticeNumber,
            String provider,
            String carrier,
            String trackingNumber,
            String trackingUrl,
            @Schema(description = "What the courier billed us; null until entered") MoneyResponse shippingCost,
            Instant shippedAt
    ) {
    }

    @Schema(name = "PickLine")
    public record Pick(String sku, String barcode, String productName, String variantName, String batchNo,
                       LocalDate expiryDate, int required, int picked) {
    }
}
