package com.biharibazaar.api.inventory.dto;

import com.biharibazaar.api.inventory.domain.WarehouseType;

public record WarehouseResponse(
        String publicId,
        String code,
        String name,
        WarehouseType type,
        String addressLine1,
        String addressLine2,
        String city,
        String region,
        String postalCode,
        String countryCode,
        String timeZone,
        String contactName,
        String contactPhone,
        String contactEmail,
        boolean active
) {
}
