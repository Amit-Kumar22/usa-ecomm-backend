package com.biharibazaar.api.sale.service;

import com.biharibazaar.api.catalog.domain.Product;
import com.biharibazaar.api.catalog.repository.ProductRepository;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.text.SlugGenerator;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.sale.domain.Sale;
import com.biharibazaar.api.sale.domain.SaleStatus;
import com.biharibazaar.api.sale.dto.SaleRequest;
import com.biharibazaar.api.sale.dto.SaleResponse;
import com.biharibazaar.api.sale.repository.SaleRepository;
import com.biharibazaar.api.security.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Admin management of sales and the storefront's view of them.
 */
@Service
@RequiredArgsConstructor
public class SaleService {

    /** Upcoming sales shown on the storefront, for a "starts in" countdown. */
    static final Duration UPCOMING = Duration.ofDays(7);

    private final SaleRepository sales;
    private final ProductRepository productRepository;
    private final SaleRunner runner;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    // ---------------------------------------------------------------- admin

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional(readOnly = true)
    public PageResponse<SaleResponse> list(SaleStatus status, int page, int size) {
        Set<SaleStatus> statuses = status == null ? EnumSet.allOf(SaleStatus.class) : EnumSet.of(status);
        Page<Sale> found = sales.findByStatusIn(statuses, PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("startsAt"), Sort.Order.desc("id"))));
        Map<Long, Product> products = products(found.getContent());
        return PageResponse.of(found, sale -> view(sale, products, true));
    }

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional(readOnly = true)
    public SaleResponse get(String saleId) {
        Sale sale = require(saleId);
        return view(sale, products(List.of(sale)), true);
    }

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public SaleResponse create(SaleRequest request) {
        Sale.Terms terms = terms(request, true);
        String slug;
        if (request.slug() != null && !request.slug().isBlank()) {
            slug = request.slug().strip();
            if (sales.existsBySlug(slug)) {
                throw new ConflictException(ErrorCode.SLUG_ALREADY_EXISTS, "A sale with slug '" + slug + "' already exists.");
            }
        } else {
            slug = SlugGenerator.unique(SlugGenerator.slugify(request.name(), "sale"), sales::existsBySlug);
        }
        Sale sale = sales.save(new Sale(slug, terms));
        return view(sale, products(List.of(sale)), true);
    }

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public SaleResponse update(String saleId, SaleRequest request) {
        Sale sale = require(saleId);
        if (sale.getStatus() != SaleStatus.SCHEDULED) {
            throw new ConflictException(ErrorCode.CONFLICT, "Only a scheduled sale can be changed. End it and "
                    + "create a new one instead.");
        }
        sale.update(terms(request, false));
        return view(sale, products(List.of(sale)), true);
    }

    /** Cancels a scheduled sale, or ends a running one now and puts the prices back. */
    @PreAuthorize(Role.HAS_ADMIN)
    public SaleResponse stop(String saleId) {
        Sale sale = require(saleId);
        SaleStatus finalStatus = sale.getStatus() == SaleStatus.RUNNING ? SaleStatus.ENDED : SaleStatus.CANCELLED;
        if (!runner.finish(sale.getId(), finalStatus, Instant.now(clock), false)) {
            throw new ConflictException(ErrorCode.CONFLICT, "This sale has already finished.");
        }
        return get(saleId);
    }

    // ---------------------------------------------------------------- storefront

    @Transactional(readOnly = true)
    public List<SaleResponse> storefront() {
        Instant now = Instant.now(clock);
        List<Sale> found = sales.findStorefront(now, now.plus(UPCOMING));
        Map<Long, Product> products = products(found);
        return found.stream().map(sale -> view(sale, products, false)).toList();
    }

    @Transactional(readOnly = true)
    public SaleResponse storefront(String slug) {
        return storefront().stream().filter(sale -> sale.slug().equals(slug)).findFirst()
                .orElseThrow(() -> NotFoundException.of("Sale", slug));
    }

    // ---------------------------------------------------------------- helpers

    private Sale.Terms terms(SaleRequest request, boolean creating) {
        List<FieldErrorItem> errors = new ArrayList<>();
        Instant now = Instant.now(clock);
        if (!request.endsAt().isAfter(request.startsAt())) {
            errors.add(new FieldErrorItem("endsAt", "must be after startsAt", "Sale"));
        }
        if (!request.endsAt().isAfter(now)) {
            errors.add(new FieldErrorItem("endsAt", "must be in the future", "Sale"));
        }
        Set<Long> productIds = new LinkedHashSet<>();
        List<String> wanted = request.productIds() == null ? List.of() : request.productIds();
        for (String id : wanted) {
            productRepository.findByPublicIdAndDeletedAtIsNull(id.strip()).ifPresentOrElse(p -> productIds.add(p.getId()),
                    () -> errors.add(new FieldErrorItem("productIds", "unknown product " + id, "Sale")));
        }
        List<String> categories = request.categoryIds() == null ? List.of() : request.categoryIds();
        for (String id : categories) {
            List<Long> inCategory = jdbc.queryForList("""
                    SELECT p.id FROM products p JOIN categories c ON c.id = p.category_id
                    WHERE c.public_id = ? AND p.deleted_at IS NULL ORDER BY p.id""", Long.class, id.strip());
            if (inCategory.isEmpty()) {
                errors.add(new FieldErrorItem("categoryIds", "no products in category " + id, "Sale"));
            }
            productIds.addAll(inCategory);
        }
        if (productIds.isEmpty() && errors.isEmpty()) {
            errors.add(new FieldErrorItem("productIds", "choose at least one product or category", "Sale"));
        }
        if (!errors.isEmpty()) {
            throw new ValidationException("The sale is not valid.", errors);
        }
        return new Sale.Terms(request.name().strip(), blank(request.description()), blank(request.bannerUrl()),
                request.percentOff(), request.startsAt(), request.endsAt(), productIds);
    }

    private Sale require(String saleId) {
        return sales.findByPublicId(saleId).orElseThrow(() -> NotFoundException.of("Sale", saleId));
    }

    private Map<Long, Product> products(Collection<Sale> found) {
        List<Long> ids = found.stream().flatMap(sale -> sale.getProductIds().stream()).distinct().toList();
        return productRepository.findAllById(ids).stream().collect(Collectors.toMap(Product::getId, Function.identity()));
    }

    private SaleResponse view(Sale sale, Map<Long, Product> products, boolean admin) {
        List<SaleResponse.SaleProduct> items = sale.getProductIds().stream().map(products::get)
                .filter(p -> p != null && (admin || p.isVisibleOnStorefront()))
                .map(p -> new SaleResponse.SaleProduct(p.getPublicId(), p.getSlug(), p.getName())).toList();
        Integer discounted = admin ? jdbc.queryForObject("SELECT COUNT(*) FROM sale_price_changes WHERE sale_id = ?",
                Integer.class, sale.getId()) : null;
        return new SaleResponse(sale.getPublicId(), sale.getSlug(), sale.getName(), sale.getDescription(),
                sale.getBannerUrl(), sale.getPercentOff(), sale.getStartsAt(), sale.getEndsAt(), sale.getStatus(),
                admin ? sale.getStartedAt() : null, admin ? sale.getEndedAt() : null, discounted, items);
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
