package com.biharibazaar.api.preorder.service;

import com.biharibazaar.api.preorder.domain.VariantPreorder;
import com.biharibazaar.api.preorder.repository.PreorderHoldRepository;
import com.biharibazaar.api.preorder.repository.VariantPreorderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * How many units of each variant can still be pre-ordered.
 */
@Component
@RequiredArgsConstructor
public class PreorderCapacity {

    private final VariantPreorderRepository preorders;
    private final PreorderHoldRepository holds;

    /** Remaining units by variant id, for switched-on variants only. */
    public Map<Long, Long> remaining(Collection<Long> variantIds) {
        if (variantIds.isEmpty()) {
            return Map.of();
        }
        List<VariantPreorder> enabled = preorders.findEnabled(variantIds);
        if (enabled.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> sold = sold(enabled.stream().map(VariantPreorder::getVariantId).toList());
        Map<Long, Long> remaining = new HashMap<>();
        enabled.forEach(p -> remaining.put(p.getVariantId(),
                Math.max(0L, p.getMaxQuantity() - sold.getOrDefault(p.getVariantId(), 0L))));
        return remaining;
    }

    /** Locks the variant's pre-order row, so two checkouts cannot both take the last units. */
    public long lockAndRemaining(Long variantId) {
        return preorders.findForUpdate(variantId).filter(VariantPreorder::isEnabled)
                .map(p -> Math.max(0L, p.getMaxQuantity() - sold(List.of(variantId)).getOrDefault(variantId, 0L)))
                .orElse(0L);
    }

    Map<Long, Long> sold(Collection<Long> variantIds) {
        return holds.soldByVariant(variantIds).stream().collect(Collectors.toMap(
                PreorderHoldRepository.VariantQuantity::getVariantId, PreorderHoldRepository.VariantQuantity::getQuantity));
    }
}
