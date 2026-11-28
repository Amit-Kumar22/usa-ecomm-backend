package com.biharibazaar.api.inventory.service;

import com.biharibazaar.api.catalog.domain.ProductVariant;
import com.biharibazaar.api.catalog.repository.ProductVariantRepository;
import com.biharibazaar.api.common.error.NotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Catalog lookups for inventory screens. Inventory stores variant ids only; names and SKUs come from here.
 */
@Component
@RequiredArgsConstructor
public class VariantDirectory {

    private final ProductVariantRepository variantRepository;

    public Map<Long, VariantInfo> byIds(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return variantRepository.findAllWithProductByIdIn(ids).stream()
                .map(VariantDirectory::info)
                .collect(Collectors.toMap(VariantInfo::id, Function.identity()));
    }

    public VariantInfo requireBySkuOrBarcode(String sku, String barcode) {
        ProductVariant variant;
        if (sku != null && !sku.isBlank()) {
            variant = variantRepository.findBySku(sku.strip().toUpperCase(Locale.ROOT))
                    .orElseThrow(() -> NotFoundException.of("SKU", sku));
        } else if (barcode != null && !barcode.isBlank()) {
            variant = variantRepository.findByBarcode(barcode.strip())
                    .orElseThrow(() -> NotFoundException.of("Barcode", barcode));
        } else {
            throw com.biharibazaar.api.common.error.ValidationException.ofField("sku", "Provide sku or barcode", "Required");
        }
        return byIds(java.util.List.of(variant.getId())).get(variant.getId());
    }

    public java.util.Optional<VariantInfo> findBySku(String sku) {
        return variantRepository.findBySku(sku.strip().toUpperCase(Locale.ROOT))
                .map(v -> byIds(java.util.List.of(v.getId())).get(v.getId()));
    }

    private static VariantInfo info(ProductVariant variant) {
        return new VariantInfo(variant.getId(), variant.getPublicId(), variant.getSku(), variant.getName(),
                variant.getProduct().getName(), variant.getBarcode());
    }

    public record VariantInfo(Long id, String publicId, String sku, String variantName, String productName, String barcode) {
    }
}
