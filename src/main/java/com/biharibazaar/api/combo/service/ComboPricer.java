package com.biharibazaar.api.combo.service;

import com.biharibazaar.api.combo.domain.ComboItem;
import com.biharibazaar.api.combo.domain.ComboOffer;
import com.biharibazaar.api.combo.repository.ComboOfferRepository;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.pricing.service.ComboDiscountSource;
import com.biharibazaar.api.pricing.service.DiscountAllocator;
import com.biharibazaar.api.pricing.service.PricingLine;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Applies live combo offers to priced lines. Each unit counts towards at most one combo. Combos are
 * tried from the biggest saving per set down, and each takes as many complete sets as the cart has left.
 */
@Component
@RequiredArgsConstructor
public class ComboPricer implements ComboDiscountSource {

    private final ComboOfferRepository repository;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public ComboDiscounts apply(List<PricingLine> lines) {
        List<ComboOffer> live = repository.findLive(Instant.now(clock));
        return apply(lines, live);
    }

    static ComboDiscounts apply(List<PricingLine> lines, List<ComboOffer> combos) {
        if (lines.isEmpty() || combos.isEmpty()) {
            return ComboDiscounts.none(lines);
        }
        Map<Long, Integer> lineIndex = new HashMap<>();
        Map<Long, Integer> remaining = new HashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            lineIndex.put(lines.get(i).variantId(), i);
            remaining.merge(lines.get(i).variantId(), lines.get(i).quantity(), Integer::sum);
        }
        record Candidate(ComboOffer combo, Money setPrice, Money perSet) {
        }
        List<Candidate> candidates = new ArrayList<>();
        for (ComboOffer combo : combos) {
            if (combo.getItems().isEmpty() || !combo.getItems().stream().allMatch(item -> lineIndex.containsKey(item.variantId()))) {
                continue;
            }
            Money setPrice = combo.getItems().stream()
                    .map(item -> lines.get(lineIndex.get(item.variantId())).unitPrice().times(item.quantity()))
                    .reduce(Money.zero(Currencies.SELLING), Money::plus);
            Money perSet = combo.discountPerSet(setPrice);
            if (perSet.isPositive()) {
                candidates.add(new Candidate(combo, setPrice, perSet));
            }
        }
        candidates.sort(Comparator.comparing((Candidate c) -> c.perSet().amountMinor()).reversed()
                .thenComparing(c -> c.combo().getSortOrder()).thenComparing(c -> c.combo().getId(),
                        Comparator.nullsLast(Comparator.naturalOrder())));

        long[] perLine = new long[lines.size()];
        List<AppliedCombo> applied = new ArrayList<>();
        for (Candidate candidate : candidates) {
            List<ComboItem> items = candidate.combo().getItems();
            int sets = items.stream().mapToInt(item -> remaining.get(item.variantId()) / item.quantity()).min().orElse(0);
            if (sets <= 0) {
                continue;
            }
            long saving = candidate.perSet().amountMinor() * sets;
            long[] weights = items.stream()
                    .mapToLong(item -> lines.get(lineIndex.get(item.variantId())).unitPrice().amountMinor()
                            * item.quantity() * sets)
                    .toArray();
            long[] shares = DiscountAllocator.allocate(saving, weights);
            for (int i = 0; i < items.size(); i++) {
                ComboItem item = items.get(i);
                perLine[lineIndex.get(item.variantId())] += shares[i];
                remaining.merge(item.variantId(), -item.quantity() * sets, Integer::sum);
            }
            applied.add(new AppliedCombo(candidate.combo().getPublicId(), candidate.combo().getSlug(),
                    candidate.combo().getName(), sets, Money.ofMinor(saving, Currencies.SELLING)));
        }
        List<Money> discounts = new ArrayList<>();
        for (long minor : perLine) {
            discounts.add(Money.ofMinor(minor, Currencies.SELLING));
        }
        return new ComboDiscounts(discounts, applied);
    }
}
