package com.biharibazaar.api.combo.service;

import com.biharibazaar.api.catalog.service.StorefrontCatalog;
import com.biharibazaar.api.catalog.service.StorefrontVariant;
import com.biharibazaar.api.combo.domain.ComboItem;
import com.biharibazaar.api.combo.domain.ComboOffer;
import com.biharibazaar.api.combo.dto.ComboRequest;
import com.biharibazaar.api.combo.dto.ComboResponse;
import com.biharibazaar.api.combo.repository.ComboOfferRepository;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.text.SlugGenerator;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.common.web.SortWhitelist;
import com.biharibazaar.api.pricing.domain.CouponType;
import com.biharibazaar.api.security.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN)
public class AdminComboService {

    private static final Set<String> SORT = Set.of("name", "sortOrder", "createdAt", "validTo");

    private final ComboOfferRepository repository;
    private final StorefrontCatalog catalog;
    private final ComboViews views;
    private final Clock clock;

    @Transactional(readOnly = true)
    public PageResponse<ComboResponse> search(String query, Boolean active, Pageable pageable) {
        SortWhitelist.require(pageable.getSort(), SORT);
        Specification<ComboOffer> spec = Specification.allOf(
                (root, q, cb) -> cb.isNull(root.get("deletedAt")),
                active == null ? null : (root, q, cb) -> cb.equal(root.get("active"), active),
                query == null || query.isBlank() ? null : (root, q, cb) -> cb.like(cb.lower(root.get("name")),
                        "%" + query.strip().toLowerCase(Locale.ROOT).replace("%", "").replace("_", "") + "%"));
        return PageResponse.of(repository.findAll(spec, pageable), views::response);
    }

    @Transactional(readOnly = true)
    public ComboResponse get(String comboId) {
        return views.response(require(comboId));
    }

    @Transactional
    public ComboResponse create(ComboRequest request) {
        String slug = slug(request, null);
        ComboOffer combo = repository.saveAndFlush(new ComboOffer(terms(request, slug)));
        log.info("Created combo {}", combo.getSlug());
        return views.response(combo);
    }

    @Transactional
    public ComboResponse update(String comboId, ComboRequest request) {
        ComboOffer combo = require(comboId);
        combo.update(terms(request, slug(request, combo)));
        log.info("Updated combo {}", combo.getSlug());
        return views.response(repository.saveAndFlush(combo));
    }

    @Transactional
    public void delete(String comboId) {
        ComboOffer combo = require(comboId);
        combo.softDelete(Instant.now(clock));
        log.info("Deleted combo {}", combo.getPublicId());
    }

    private ComboOffer require(String comboId) {
        return repository.findByPublicIdAndDeletedAtIsNull(comboId).orElseThrow(() -> NotFoundException.of("Combo", comboId));
    }

    private String slug(ComboRequest request, ComboOffer current) {
        if (request.slug() != null && !request.slug().isBlank()) {
            String wanted = request.slug().strip();
            if ((current == null || !current.getSlug().equals(wanted)) && repository.existsBySlug(wanted)) {
                throw new ConflictException("Another combo already uses the slug " + wanted + ".");
            }
            return wanted;
        }
        if (current != null) {
            return current.getSlug();
        }
        return SlugGenerator.unique(SlugGenerator.slugify(request.name(), "combo"), repository::existsBySlug);
    }

    private ComboOffer.ComboTerms terms(ComboRequest r, String slug) {
        List<FieldErrorItem> errors = new ArrayList<>();
        boolean percentage = r.discountType() == CouponType.PERCENTAGE;
        if (percentage == (r.percentOff() == null)) {
            errors.add(new FieldErrorItem("percentOff", percentage ? "is required" : "only for PERCENTAGE combos", "ComboType"));
        }
        if (percentage == (r.amountOff() != null)) {
            errors.add(new FieldErrorItem("amountOff", percentage ? "only for FLAT combos" : "is required", "ComboType"));
        }
        if (r.validFrom() != null && r.validTo() != null && !r.validFrom().isBefore(r.validTo())) {
            errors.add(new FieldErrorItem("validTo", "must be after validFrom", "DateRange"));
        }
        List<ComboItem> items = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        int units = 0;
        for (int i = 0; i < r.items().size(); i++) {
            ComboRequest.Item item = r.items().get(i);
            StorefrontVariant variant = catalog.variantByPublicId(item.variantId()).orElse(null);
            if (variant == null) {
                errors.add(new FieldErrorItem("items[" + i + "].variantId", "is not a live variant", "UnknownVariant"));
                continue;
            }
            if (!seen.add(variant.id())) {
                errors.add(new FieldErrorItem("items[" + i + "].variantId", "is listed twice", "Duplicate"));
                continue;
            }
            units += item.quantity();
            items.add(new ComboItem(variant.id(), item.quantity()));
        }
        if (units > 0 && units < 2) {
            errors.add(new FieldErrorItem("items", "one set needs at least 2 units in all", "ComboSize"));
        }
        if (!errors.isEmpty()) {
            throw new ValidationException("Some combo fields are invalid.", errors);
        }
        return new ComboOffer.ComboTerms(slug, r.name(), blankToNull(r.description()), blankToNull(r.imageUrl()),
                r.discountType(), r.percentOff(),
                r.amountOff() == null ? null : Money.ofMajor(r.amountOff(), Currencies.SELLING),
                r.validFrom(), r.validTo(), r.active(), r.sortOrder() == null ? 0 : r.sortOrder(), items);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
