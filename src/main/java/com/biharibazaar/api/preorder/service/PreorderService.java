package com.biharibazaar.api.preorder.service;

import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.inventory.service.BatchStockAvailabilityService;
import com.biharibazaar.api.preorder.domain.PreorderHoldStatus;
import com.biharibazaar.api.preorder.domain.VariantPreorder;
import com.biharibazaar.api.preorder.dto.PreorderAllocationResponse;
import com.biharibazaar.api.preorder.dto.PreorderHoldResponse;
import com.biharibazaar.api.preorder.dto.PreorderSettingsRequest;
import com.biharibazaar.api.preorder.dto.PreorderVariantResponse;
import com.biharibazaar.api.preorder.dto.PublicPreorderResponse;
import com.biharibazaar.api.preorder.repository.VariantPreorderRepository;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Pre-order settings per variant and the lists staff and customers see.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PreorderService {

    private static final String HOLDS = """
            SELECT o.public_id AS order_id, o.order_number, v.public_id AS variant_id, v.sku, p.name AS product_name,
                   v.name AS variant_name, h.quantity, h.status, vp.ships_on, h.created_at, h.allocated_at
            FROM preorder_holds h
            JOIN orders o ON o.order_number = h.order_reference
            JOIN product_variants v ON v.id = h.variant_id
            JOIN products p ON p.id = v.product_id
            LEFT JOIN variant_preorders vp ON vp.variant_id = h.variant_id
            """;

    private final VariantPreorderRepository preorders;
    private final PreorderCapacity capacity;
    private final BatchStockAvailabilityService stock;
    private final PreorderAllocator allocator;
    private final UserLookup userLookup;
    private final JdbcTemplate jdbc;

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public List<PreorderVariantResponse> variants() {
        List<VariantRow> rows = jdbc.query("""
                SELECT vp.variant_id, v.public_id, v.sku, p.name AS product_name, v.name AS variant_name, p.slug,
                       vp.enabled, vp.ships_on, vp.max_quantity, vp.note
                FROM variant_preorders vp JOIN product_variants v ON v.id = vp.variant_id
                JOIN products p ON p.id = v.product_id ORDER BY vp.updated_at DESC""", PreorderService::variantRow);
        List<Long> ids = rows.stream().map(VariantRow::id).toList();
        Map<Long, Long> sold = ids.isEmpty() ? Map.of() : capacity.sold(ids);
        Map<Long, Long> inStock = stock.sellableQuantities(ids);
        return rows.stream().map(r -> view(r, sold.getOrDefault(r.id(), 0L), inStock.getOrDefault(r.id(), 0L))).toList();
    }

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public PreorderVariantResponse update(String variantPublicId, PreorderSettingsRequest r) {
        Long variantId = variantId(variantPublicId);
        VariantPreorder preorder = preorders.findById(variantId).orElseGet(() -> new VariantPreorder(variantId));
        preorder.update(r.enabled(), r.shipsOn(), r.maxQuantity(),
                r.note() == null || r.note().isBlank() ? null : r.note().strip());
        preorders.saveAndFlush(preorder);
        log.info("Pre-order of variant {} set to enabled={} max={} by {}", variantPublicId, r.enabled(), r.maxQuantity(),
                CurrentUser.publicId());
        return variants().stream().filter(v -> v.variantId().equals(variantPublicId)).findFirst().orElseThrow();
    }

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public List<PreorderHoldResponse> holds(PreorderHoldStatus status) {
        PreorderHoldStatus wanted = status == null ? PreorderHoldStatus.CONFIRMED : status;
        return jdbc.query(HOLDS + " WHERE h.status = ? ORDER BY h.id LIMIT 500", PreorderService::holdRow, wanted.name());
    }

    @PreAuthorize(Role.HAS_ADMIN)
    public PreorderAllocationResponse allocateNow() {
        int done = allocator.allocateWaiting();
        log.info("Pre-order allocation run by {}: {} order(s)", CurrentUser.publicId(), done);
        return new PreorderAllocationResponse(done);
    }

    @Transactional(readOnly = true)
    public List<PublicPreorderResponse> forProduct(String productSlug) {
        List<Long> ids = jdbc.queryForList("""
                SELECT v.id FROM product_variants v JOIN products p ON p.id = v.product_id
                JOIN variant_preorders vp ON vp.variant_id = v.id
                WHERE p.slug = ? AND p.status = 'ACTIVE' AND vp.enabled = TRUE""", Long.class, productSlug);
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Long> remaining = capacity.remaining(ids);
        Map<Long, Long> inStock = stock.sellableQuantities(ids);
        Map<Long, VariantPreorder> settings = preorders.findAllById(ids).stream()
                .collect(java.util.stream.Collectors.toMap(VariantPreorder::getVariantId, p -> p));
        Map<Long, String> publicIds = jdbc.query("SELECT id, public_id FROM product_variants WHERE id IN ("
                        + String.join(",", ids.stream().map(String::valueOf).toList()) + ")",
                rs -> {
                    Map<Long, String> m = new java.util.HashMap<>();
                    while (rs.next()) {
                        m.put(rs.getLong(1), rs.getString(2));
                    }
                    return m;
                });
        return ids.stream().map(id -> {
            long left = remaining.getOrDefault(id, 0L);
            VariantPreorder p = settings.get(id);
            return new PublicPreorderResponse(publicIds.get(id), left > 0 && inStock.getOrDefault(id, 0L) <= 0,
                    p.getShipsOn(), p.getNote(), left);
        }).toList();
    }

    @Transactional(readOnly = true)
    public List<PreorderHoldResponse> mine(String userPublicId) {
        User user = userLookup.requireActiveCaller(userPublicId);
        return jdbc.query(HOLDS + " WHERE o.user_id = ? AND h.status <> 'RELEASED' ORDER BY h.id DESC LIMIT 100",
                PreorderService::holdRow, user.getId());
    }

    private Long variantId(String publicId) {
        return jdbc.query("SELECT id FROM product_variants WHERE public_id = ?", (rs, i) -> rs.getLong(1), publicId)
                .stream().findFirst().orElseThrow(() -> NotFoundException.of("Variant", publicId));
    }

    private static PreorderVariantResponse view(VariantRow r, long sold, long inStock) {
        return new PreorderVariantResponse(r.publicId(), r.sku(), r.productName(), r.variantName(), r.slug(), r.enabled(),
                r.shipsOn(), r.max(), sold, Math.max(0, r.max() - sold), r.note(), inStock <= 0);
    }

    private static VariantRow variantRow(ResultSet rs, int i) throws SQLException {
        java.sql.Date ships = rs.getDate("ships_on");
        return new VariantRow(rs.getLong("variant_id"), rs.getString("public_id"), rs.getString("sku"),
                rs.getString("product_name"), rs.getString("variant_name"), rs.getString("slug"), rs.getBoolean("enabled"),
                ships == null ? null : ships.toLocalDate(), rs.getInt("max_quantity"), rs.getString("note"));
    }

    private static PreorderHoldResponse holdRow(ResultSet rs, int i) throws SQLException {
        java.sql.Date ships = rs.getDate("ships_on");
        Timestamp allocated = rs.getTimestamp("allocated_at");
        return new PreorderHoldResponse(rs.getString("order_id"), rs.getString("order_number"), rs.getString("variant_id"),
                rs.getString("sku"), rs.getString("product_name"), rs.getString("variant_name"), rs.getInt("quantity"),
                PreorderHoldStatus.valueOf(rs.getString("status")), ships == null ? null : ships.toLocalDate(),
                rs.getTimestamp("created_at").toInstant(), allocated == null ? null : allocated.toInstant());
    }

    private record VariantRow(Long id, String publicId, String sku, String productName, String variantName, String slug,
                              boolean enabled, LocalDate shipsOn, int max, String note) {
    }
}
