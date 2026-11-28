package com.biharibazaar.api.inventory;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.inventory.config.InventoryProperties;
import com.biharibazaar.api.inventory.domain.QcStatus;
import com.biharibazaar.api.inventory.domain.StockBatch;
import com.biharibazaar.api.inventory.domain.Warehouse;
import com.biharibazaar.api.inventory.domain.WarehouseType;
import com.biharibazaar.api.inventory.service.BatchStockAvailabilityService;
import com.biharibazaar.api.inventory.service.SellabilityPolicy;
import com.biharibazaar.api.inventory.service.StockStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SellabilityAndBatchTest {

    private static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    @Test
    void cutoffUsesWarehouseDateTransitAndMinimumShelfLife() {
        // 20:00 UTC on 28 Nov is already 29 Nov in India.
        Clock clock = Clock.fixed(Instant.parse("2026-11-28T20:00:00Z"), ZoneOffset.UTC);
        SellabilityPolicy policy = new SellabilityPolicy(properties(10, 30), clock);

        assertThat(policy.today()).isEqualTo(LocalDate.of(2026, 11, 29));
        assertThat(policy.expectedDeliveryDate()).isEqualTo(LocalDate.of(2026, 12, 9));
        assertThat(policy.cutoffDate()).isEqualTo(LocalDate.of(2027, 1, 8));
    }

    @Test
    void batchIsSellableOnlyAfterQcAndWithEnoughShelfLife() {
        LocalDate cutoff = LocalDate.of(2027, 1, 8);
        StockBatch batch = batch(cutoff, 10);
        assertThat(batch.isSellable(cutoff)).isFalse();

        batch.recordQc(QcStatus.PASSED, null, "staff", Instant.now());
        assertThat(batch.isSellable(cutoff)).isTrue();
        assertThat(batch.isSellable(cutoff.plusDays(1))).isFalse();

        batch.markExpired();
        assertThat(batch.isSellable(cutoff)).isFalse();
    }

    @Test
    void quantitiesCannotBreakInvariants() {
        StockBatch batch = batch(LocalDate.of(2027, 6, 1), 10);
        StockBatch.Deltas reserved = batch.apply(0, 4, 0);
        assertThat(reserved.availableAfter()).isEqualTo(10);
        assertThat(batch.free()).isEqualTo(6);

        assertThatThrownBy(() -> batch.apply(0, 7, 0)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> batch.apply(-7, 0, 0)).isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> batch.apply(0, -5, 0)).isInstanceOf(BusinessRuleException.class);
        assertThat(batch.getQtyReserved()).isEqualTo(4);
    }

    @Test
    void qcCanBeRecordedOnlyOnce() {
        StockBatch batch = batch(LocalDate.of(2027, 6, 1), 10);
        batch.recordQc(QcStatus.FAILED, "mould", "staff", Instant.now());
        assertThatThrownBy(() -> batch.recordQc(QcStatus.PASSED, null, "staff", Instant.now()))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void stockStatusThresholds() {
        assertThat(BatchStockAvailabilityService.classify(0, 5)).isEqualTo(StockStatus.OUT_OF_STOCK);
        assertThat(BatchStockAvailabilityService.classify(5, 5)).isEqualTo(StockStatus.LOW_STOCK);
        assertThat(BatchStockAvailabilityService.classify(6, 5)).isEqualTo(StockStatus.IN_STOCK);
    }

    private static StockBatch batch(LocalDate expiry, int quantity) {
        Warehouse warehouse = new Warehouse("IN-TEST", WarehouseType.ORIGIN, new Warehouse.WarehouseDetails("Test", null,
                null, "Patna", "Bihar", null, "IN", "Asia/Kolkata", null, null, null));
        return new StockBatch(warehouse, 1L, new StockBatch.Receipt(null, null, null, "B1", null, expiry, quantity, 100));
    }

    private static InventoryProperties properties(int transit, int minShelfLife) {
        return new InventoryProperties(INDIA, minShelfLife, transit, Duration.ofMinutes(15), 10, 45, BigDecimal.valueOf(5000),
                List.of(), new InventoryProperties.Jobs(false, Duration.ofMinutes(1), "0 0 0 * * *", "0 0 9 * * *"),
                new InventoryProperties.OriginWarehouse(null, null, null, null, null, null, null, null, null, null, null, null));
    }
}
