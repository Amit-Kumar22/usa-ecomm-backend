package com.biharibazaar.api.inventory;

import com.biharibazaar.api.inventory.service.InsufficientStockException;
import com.biharibazaar.api.inventory.service.InventoryReservationService;
import com.biharibazaar.api.inventory.service.ReservationLine;
import com.biharibazaar.api.inventory.service.ReservationResult;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.InventoryFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InventoryReservationIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private InventoryReservationService reservations;

    private CatalogFixtures catalog;
    private InventoryFixtures inventory;
    private String categoryId;

    @BeforeEach
    void setUp() {
        String adminToken = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        catalog = new CatalogFixtures(api, restTemplate, jdbc, adminToken);
        inventory = new InventoryFixtures(api, adminToken);
        categoryId = catalog.category(CatalogFixtures.unique("Reserve "), null).path("publicId").asText();
    }

    @Test
    void reservesFirstExpiryFirstAndSkipsBatchesWithTooLittleShelfLife() {
        Variant variant = variant();
        // Cutoff = today + 10 transit days + 30 days minimum shelf life = today + 40.
        List<String> batches = inventory.stockBatches(variant.publicId, new int[][]{{5, 200}, {5, 100}, {5, 35}});
        String late = batches.get(0);
        String early = batches.get(1);
        String tooShort = batches.get(2);

        ReservationResult first = reservations.reserve(order(), List.of(new ReservationLine(variant.id, 7)));

        assertThat(first.allocations()).hasSize(2);
        assertThat(first.allocations().get(0).batchId()).isEqualTo(batchId(early));
        assertThat(first.allocations().get(0).quantity()).isEqualTo(5);
        assertThat(first.allocations().get(1).batchId()).isEqualTo(batchId(late));
        assertThat(first.allocations().get(1).quantity()).isEqualTo(2);
        assertThat(reserved(tooShort)).isZero();
        assertThat(first.expiresAt()).isAfter(Instant.now().plusSeconds(14 * 60));

        reservations.reserve(order(), List.of(new ReservationLine(variant.id, 3)));
        assertThatThrownBy(() -> reservations.reserve(order(), List.of(new ReservationLine(variant.id, 1))))
                .isInstanceOf(InsufficientStockException.class)
                .hasMessageContaining("Only 0 unit(s) available");
        assertThat(reserved(late) + reserved(early)).isEqualTo(10);
    }

    @Test
    void multiLineReservationIsAllOrNothing() {
        Variant a = variant();
        Variant b = variant();
        inventory.stockBatches(a.publicId, new int[][]{{10, 200}});
        inventory.stockBatches(b.publicId, new int[][]{{2, 200}});

        assertThatThrownBy(() -> reservations.reserve(order(),
                List.of(new ReservationLine(a.id, 5), new ReservationLine(b.id, 3))))
                .isInstanceOf(InsufficientStockException.class);

        assertThat(totalReserved(a.id)).isZero();
        assertThat(totalReserved(b.id)).isZero();
    }

    @Test
    void sameOrderReservingTwiceIsIdempotent() {
        Variant variant = variant();
        inventory.stockBatches(variant.publicId, new int[][]{{10, 200}});
        String order = order();

        reservations.reserve(order, List.of(new ReservationLine(variant.id, 4)));
        ReservationResult again = reservations.reserve(order, List.of(new ReservationLine(variant.id, 4)));

        assertThat(again.allocations()).hasSize(1);
        assertThat(totalReserved(variant.id)).isEqualTo(4);
    }

    @Test
    void expiredReservationsAreReleasedButConfirmedOnesAreKept() {
        Variant variant = variant();
        inventory.stockBatches(variant.publicId, new int[][]{{10, 200}});
        String abandoned = order();
        String paid = order();
        reservations.reserve(abandoned, List.of(new ReservationLine(variant.id, 3)));
        reservations.reserve(paid, List.of(new ReservationLine(variant.id, 2)));
        reservations.confirm(paid);
        jdbc.update("UPDATE inventory_reservations SET expires_at = ? WHERE order_reference = ? AND status = 'ACTIVE'",
                java.sql.Timestamp.from(Instant.now().minusSeconds(60)), abandoned);

        int released = reservations.releaseExpired(Instant.now());

        assertThat(released).isGreaterThanOrEqualTo(1);
        assertThat(status(abandoned)).isEqualTo("EXPIRED");
        assertThat(status(paid)).isEqualTo("CONFIRMED");
        assertThat(totalReserved(variant.id)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM stock_movements WHERE movement_type = 'RELEASE' "
                + "AND reference_id = ?", Integer.class, abandoned)).isEqualTo(1);
    }

    @Test
    void consumeShipsStockAndReleaseIsIdempotent() {
        Variant variant = variant();
        String batch = inventory.stockBatches(variant.publicId, new int[][]{{10, 200}}).getFirst();
        String shipped = order();
        String cancelled = order();
        reservations.reserve(shipped, List.of(new ReservationLine(variant.id, 4)));
        reservations.reserve(cancelled, List.of(new ReservationLine(variant.id, 1)));

        reservations.consume(shipped);
        reservations.release(cancelled, "Customer cancelled");
        reservations.release(cancelled, "Customer cancelled");

        Map<String, Object> row = jdbc.queryForMap("SELECT qty_available, qty_reserved FROM stock_batches WHERE public_id = ?",
                batch);
        assertThat(((Number) row.get("qty_available")).intValue()).isEqualTo(6);
        assertThat(((Number) row.get("qty_reserved")).intValue()).isZero();
        assertThat(status(shipped)).isEqualTo("CONSUMED");
        assertThat(status(cancelled)).isEqualTo("RELEASED");
    }

    @Test
    void parallelOrdersNeverOversell() throws Exception {
        Variant variant = variant();
        inventory.stockBatches(variant.publicId, new int[][]{{6, 200}, {4, 120}});
        int threads = 40;
        ExecutorService pool = Executors.newFixedThreadPool(16);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Callable<Void> task = () -> {
                start.await();
                try {
                    reservations.reserve(order(), List.of(new ReservationLine(variant.id, 1)));
                    succeeded.incrementAndGet();
                } catch (InsufficientStockException ex) {
                    rejected.incrementAndGet();
                }
                return null;
            };
            futures.add(pool.submit(task));
        }
        start.countDown();
        for (Future<?> future : futures) {
            future.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();

        assertThat(succeeded.get()).isEqualTo(10);
        assertThat(rejected.get()).isEqualTo(30);
        assertThat(totalReserved(variant.id)).isEqualTo(10);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM stock_batches WHERE variant_id = ? AND qty_reserved > qty_available",
                Integer.class, variant.id)).isZero();
        assertThat(jdbc.queryForObject("SELECT COALESCE(SUM(reserved_delta), 0) FROM stock_movements WHERE variant_id = ? "
                + "AND movement_type = 'RESERVE'", Integer.class, variant.id)).isEqualTo(10);
    }

    private Variant variant() {
        String sku = CatalogFixtures.unique("RSV").toUpperCase();
        JsonNode product = catalog.activeProduct(CatalogFixtures.unique("Makhana "), categoryId, List.of(), sku, "9.99");
        String publicId = product.path("variants").get(0).path("publicId").asText();
        Long id = jdbc.queryForObject("SELECT id FROM product_variants WHERE public_id = ?", Long.class, publicId);
        return new Variant(id, publicId);
    }

    private long batchId(String publicId) {
        return jdbc.queryForObject("SELECT id FROM stock_batches WHERE public_id = ?", Long.class, publicId);
    }

    private int reserved(String batchPublicId) {
        return jdbc.queryForObject("SELECT qty_reserved FROM stock_batches WHERE public_id = ?", Integer.class, batchPublicId);
    }

    private int totalReserved(Long variantId) {
        return jdbc.queryForObject("SELECT COALESCE(SUM(qty_reserved), 0) FROM stock_batches WHERE variant_id = ?",
                Integer.class, variantId);
    }

    private String status(String order) {
        return jdbc.queryForObject("SELECT DISTINCT status FROM inventory_reservations WHERE order_reference = ?",
                String.class, order);
    }

    private static String order() {
        return "ORD-" + UUID.randomUUID();
    }

    private record Variant(Long id, String publicId) {
    }
}
