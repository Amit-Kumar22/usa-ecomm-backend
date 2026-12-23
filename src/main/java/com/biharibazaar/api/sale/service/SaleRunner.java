package com.biharibazaar.api.sale.service;

import com.biharibazaar.api.catalog.service.CatalogCacheInvalidator;
import com.biharibazaar.api.sale.domain.Sale;
import com.biharibazaar.api.sale.domain.SaleStatus;
import com.biharibazaar.api.sale.repository.SaleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Starts and ends sales by changing the variants' prices. Each sale is one transaction.
 *
 * <p>At the start every live variant of the sale's products that is not already in another running sale gets
 * {@code price = original x (1 - percent)}, and the original price becomes the compare-at price (an existing,
 * higher compare-at price is kept). At the end prices go back, unless staff changed the price meanwhile.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SaleRunner {

    private final SaleRepository sales;
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final CatalogCacheInvalidator catalogCache;

    /** Starts and ends every sale that is due. Returns how many sales changed. */
    public int runDue(Instant now) {
        int changed = 0;
        for (Long id : sales.findDueToEnd(now)) {
            changed += finish(id, SaleStatus.ENDED, now, true) ? 1 : 0;
        }
        for (Long id : sales.findDueToStart(now)) {
            changed += start(id, now) ? 1 : 0;
        }
        return changed;
    }

    boolean start(Long saleId, Instant now) {
        return Boolean.TRUE.equals(transactions.execute(status -> {
            Sale sale = sales.findByIdForUpdate(saleId).orElseThrow();
            if (sale.getStatus() != SaleStatus.SCHEDULED || sale.getStartsAt().isAfter(now)) {
                return false;
            }
            if (!sale.getEndsAt().isAfter(now)) {
                sale.finish(SaleStatus.ENDED, now);
                log.info("Sale {} ended before it could start", sale.getPublicId());
                return true;
            }
            int applied = sale.getProductIds().isEmpty() ? 0 : apply(sale);
            sale.markRunning(now);
            catalogCache.invalidateAfterCommit();
            log.info("Sale {} started: {}% off {} variant(s)", sale.getPublicId(), sale.getPercentOff(), applied);
            return true;
        }));
    }

    /** Ends or cancels the sale, putting prices back when it was running. */
    public boolean finish(Long saleId, SaleStatus finalStatus, Instant now, boolean onlyWhenDue) {
        return Boolean.TRUE.equals(transactions.execute(status -> {
            Sale sale = sales.findByIdForUpdate(saleId).orElseThrow();
            boolean running = sale.getStatus() == SaleStatus.RUNNING;
            if (!running && sale.getStatus() != SaleStatus.SCHEDULED) {
                return false;
            }
            if (onlyWhenDue && (!running || sale.getEndsAt().isAfter(now))) {
                return false;
            }
            int restored = running ? restore(sale) : 0;
            sale.finish(finalStatus, now);
            if (running) {
                catalogCache.invalidateAfterCommit();
            }
            log.info("Sale {} {}: {} price(s) restored", sale.getPublicId(), finalStatus, restored);
            return true;
        }));
    }

    private int apply(Sale sale) {
        String ids = String.join(",", sale.getProductIds().stream().map(id -> "?").toList());
        List<Map<String, Object>> variants = jdbc.queryForList("""
                SELECT v.id, v.price_amount_minor, v.compare_at_amount_minor FROM product_variants v
                WHERE v.product_id IN (%s) AND v.deleted_at IS NULL AND v.active = TRUE
                  AND NOT EXISTS (SELECT 1 FROM sale_price_changes c WHERE c.variant_id = v.id AND c.restored = FALSE)
                ORDER BY v.id FOR UPDATE""".formatted(ids), sale.getProductIds().toArray());
        BigDecimal keep = BigDecimal.valueOf(100).subtract(sale.getPercentOff());
        int applied = 0;
        for (Map<String, Object> variant : variants) {
            long id = ((Number) variant.get("id")).longValue();
            long original = ((Number) variant.get("price_amount_minor")).longValue();
            Number compare = (Number) variant.get("compare_at_amount_minor");
            long salePrice = BigDecimal.valueOf(original).multiply(keep)
                    .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).longValueExact();
            if (salePrice < 1 || salePrice >= original) {
                continue;
            }
            long newCompare = compare != null && compare.longValue() > original ? compare.longValue() : original;
            jdbc.update("""
                    INSERT INTO sale_price_changes (sale_id, variant_id, original_price_minor, original_compare_minor,
                        sale_price_minor) VALUES (?, ?, ?, ?, ?)""", sale.getId(), id, original,
                    compare == null ? null : compare.longValue(), salePrice);
            jdbc.update("""
                    UPDATE product_variants SET price_amount_minor = ?, compare_at_amount_minor = ?,
                        compare_at_currency = price_currency, version = version + 1 WHERE id = ?""",
                    salePrice, newCompare, id);
            applied++;
        }
        return applied;
    }

    private int restore(Sale sale) {
        int restored = jdbc.update("""
                UPDATE product_variants v JOIN sale_price_changes c ON c.variant_id = v.id
                SET v.price_amount_minor = c.original_price_minor,
                    v.compare_at_amount_minor = c.original_compare_minor,
                    v.compare_at_currency = CASE WHEN c.original_compare_minor IS NULL THEN NULL ELSE v.price_currency END,
                    v.version = v.version + 1
                WHERE c.sale_id = ? AND c.restored = FALSE AND v.price_amount_minor = c.sale_price_minor""",
                sale.getId());
        jdbc.update("UPDATE sale_price_changes SET restored = TRUE WHERE sale_id = ?", sale.getId());
        return restored;
    }
}
