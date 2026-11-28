package com.biharibazaar.api.inventory;

import com.biharibazaar.api.inventory.job.InventoryJobs;
import com.biharibazaar.api.inventory.repository.StockMovementRepository;
import com.biharibazaar.api.inventory.service.InventoryAlertService;
import com.biharibazaar.api.notification.InventoryAlert;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient.Response;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.InventoryFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

class WarehouseOperationsIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private InventoryJobs jobs;

    @Autowired
    private InventoryAlertService alertService;

    private String adminToken;
    private CatalogFixtures catalog;
    private InventoryFixtures inventory;
    private String staff;

    @BeforeEach
    void setUp() {
        adminToken = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        catalog = new CatalogFixtures(api, restTemplate, jdbc, adminToken);
        inventory = new InventoryFixtures(api, adminToken);
        staff = inventory.staffToken("WAREHOUSE_STAFF");
    }

    @Test
    void smallAdjustmentsApplyAndLargeOnesNeedAnotherAdmin() {
        Stock stock = stock(100);

        Response small = api.post("/api/v1/warehouse/stock-adjustments",
                Map.of("batchId", stock.batchId, "quantityDelta", 2, "reason", "Found in recount"), staff);
        assertThat(small.status()).as(small.raw()).isEqualTo(201);
        assertThat(small.json().path("status").asText()).isEqualTo("APPLIED");
        assertThat(available(stock.batchId)).isEqualTo(102);

        Response large = api.post("/api/v1/warehouse/stock-adjustments",
                Map.of("batchId", stock.batchId, "quantityDelta", -60, "reason", "Rodent damage found"), staff);
        assertThat(large.json().path("status").asText()).isEqualTo("PENDING_APPROVAL");
        assertThat(large.json().path("value").path("amount").asText()).isEqualTo("6000.00");
        assertThat(available(stock.batchId)).isEqualTo(102);
        String adjustmentId = large.json().path("publicId").asText();

        assertThat(api.post("/api/v1/admin/inventory/adjustments/" + adjustmentId + "/approve", null, staff).status())
                .isEqualTo(403);
        Response queue = api.get("/api/v1/admin/inventory/adjustments?status=PENDING_APPROVAL", adminToken);
        assertThat(queue.raw()).contains(adjustmentId);

        Response approved = api.post("/api/v1/admin/inventory/adjustments/" + adjustmentId + "/approve",
                Map.of("note", "Verified photos"), adminToken);
        assertThat(approved.status()).as(approved.raw()).isEqualTo(200);
        assertThat(approved.json().path("status").asText()).isEqualTo("APPLIED");
        assertThat(available(stock.batchId)).isEqualTo(42);

        assertThat(api.post("/api/v1/admin/inventory/adjustments/" + adjustmentId + "/approve", null, adminToken).status())
                .isEqualTo(422);
    }

    @Test
    void requesterCannotApproveOwnAdjustment() {
        Stock stock = stock(100);
        Response large = api.post("/api/v1/warehouse/stock-adjustments",
                Map.of("batchId", stock.batchId, "quantityDelta", 80, "reason", "Unrecorded delivery"), adminToken);
        String adjustmentId = large.json().path("publicId").asText();

        Response self = api.post("/api/v1/admin/inventory/adjustments/" + adjustmentId + "/approve", null, adminToken);
        assertThat(self.status()).isEqualTo(422);
        assertThat(self.json().path("detail").asText()).contains("someone other than the requester");

        String otherAdmin = inventory.staffToken("ADMIN");
        Response rejected = api.post("/api/v1/admin/inventory/adjustments/" + adjustmentId + "/reject",
                Map.of("note", "No delivery note"), otherAdmin);
        assertThat(rejected.json().path("status").asText()).isEqualTo("REJECTED");
        assertThat(available(stock.batchId)).isEqualTo(100);
    }

    @Test
    void writeOffsAndFailedQcMoveStockToDamaged() {
        Stock stock = stock(20);

        Response damage = api.post("/api/v1/warehouse/batches/" + stock.batchId + "/write-offs",
                Map.of("type", "DAMAGE", "quantity", 3, "reason", "Crushed packets"), staff);
        assertThat(damage.status()).as(damage.raw()).isEqualTo(200);
        assertThat(damage.json().path("qtyAvailable").asInt()).isEqualTo(17);
        assertThat(damage.json().path("qtyDamaged").asInt()).isEqualTo(3);

        Response tooMuch = api.post("/api/v1/warehouse/batches/" + stock.batchId + "/write-offs",
                Map.of("type", "DAMAGE", "quantity", 18, "reason", "x"), staff);
        assertThat(tooMuch.status()).isEqualTo(409);
        assertThat(tooMuch.errorCode()).isEqualTo("INSUFFICIENT_STOCK");

        String supplierId = inventory.supplier();
        JsonNode po = inventory.sentPurchaseOrder(supplierId, stock.variantId, 10, "50.00");
        String failedBatch = inventory.receive(staff, po, 10, CatalogFixtures.unique("QF-"),
                InventoryFixtures.today().plusDays(90)).json().path("batches").get(0).path("publicId").asText();
        Response failed = api.post("/api/v1/warehouse/batches/" + failedBatch + "/qc",
                Map.of("result", "FAILED", "notes", "Mould"), staff);
        assertThat(failed.json().path("qtyAvailable").asInt()).isZero();
        assertThat(failed.json().path("qtyDamaged").asInt()).isEqualTo(10);
        assertThat(api.post("/api/v1/warehouse/batches/" + failedBatch + "/qc", Map.of("result", "PASSED"), staff).status())
                .isEqualTo(422);
    }

    @Test
    void dashboardMovementsAndCsvExport() {
        Stock stock = stock(8);
        api.put("/api/v1/admin/inventory/variants/" + stock.variantId + "/threshold", Map.of("lowStockThreshold", 10),
                adminToken);

        Response lowStock = api.get("/api/v1/admin/inventory/stock?lowStock=true&q=" + stock.sku, adminToken);
        assertThat(lowStock.status()).as(lowStock.raw()).isEqualTo(200);
        JsonNode row = lowStock.json().path("content").get(0);
        assertThat(row.path("sku").asText()).isEqualTo(stock.sku);
        assertThat(row.path("sellable").asLong()).isEqualTo(8);
        assertThat(row.path("stockStatus").asText()).isEqualTo("LOW_STOCK");

        Response movements = api.get("/api/v1/admin/inventory/movements?sku=" + stock.sku, adminToken);
        assertThat(movements.json().path("content").toString()).contains("RECEIPT");

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(adminToken);
        var csv = restTemplate.exchange("/api/v1/admin/inventory/movements/export?sku=" + stock.sku, HttpMethod.GET,
                new HttpEntity<>(headers), byte[].class);
        String body = new String(csv.getBody(), StandardCharsets.UTF_8);
        assertThat(body).startsWith("﻿occurred_at_utc,occurred_at_asia_kolkata,type,sku").contains("RECEIPT," + stock.sku);

        var stockCsv = restTemplate.exchange("/api/v1/admin/inventory/stock/export", HttpMethod.GET,
                new HttpEntity<>(headers), byte[].class);
        assertThat(new String(stockCsv.getBody(), StandardCharsets.UTF_8)).contains(stock.sku);

        assertThat(api.get("/api/v1/admin/inventory/near-expiry?days=365", adminToken).raw()).contains(stock.sku);
    }

    @Test
    void ledgerIsInsertOnly() {
        List<String> methods = Arrays.stream(StockMovementRepository.class.getMethods()).map(Method::getName).toList();
        assertThat(methods).contains("save").noneMatch(name -> name.startsWith("delete") || name.startsWith("update"));
        assertThat(com.biharibazaar.api.inventory.domain.StockMovement.class
                .isAnnotationPresent(org.hibernate.annotations.Immutable.class)).isTrue();
    }

    @Test
    void expiryJobWritesOffExpiredBatchesUnderShedLock() {
        Stock stock = stock(10);
        jdbc.update("UPDATE stock_batches SET expiry_date = DATE_SUB(CURRENT_DATE, INTERVAL 2 DAY) WHERE public_id = ?",
                stock.batchId);

        jobs.markExpiredBatches();

        assertThat(jdbc.queryForObject("SELECT status FROM stock_batches WHERE public_id = ?", String.class, stock.batchId))
                .isEqualTo("EXPIRED");
        assertThat(available(stock.batchId)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM stock_movements m JOIN stock_batches b ON b.id = m.batch_id "
                + "WHERE b.public_id = ? AND m.movement_type = 'EXPIRED'", Integer.class, stock.batchId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM shedlock WHERE name = 'inventory.markExpiredBatches'",
                Integer.class)).isEqualTo(1);
    }

    @Test
    void dailyAlertGoesToAdmins() {
        Stock stock = stock(3);
        api.put("/api/v1/admin/inventory/variants/" + stock.variantId + "/threshold", Map.of("lowStockThreshold", 5),
                adminToken);

        int recipients = alertService.sendDailyAlert();

        assertThat(recipients).isGreaterThanOrEqualTo(1);
        ArgumentCaptor<InventoryAlert> alert = ArgumentCaptor.forClass(InventoryAlert.class);
        verify(notificationService, atLeastOnce()).sendInventoryAlert(any(), alert.capture());
        assertThat(alert.getValue().lowStock()).anyMatch(item -> item.sku().equals(stock.sku));
    }

    @Test
    void originWarehouseIsBootstrappedFromConfiguration() {
        JsonNode warehouses = api.get("/api/v1/admin/inventory/warehouses", adminToken).json();
        assertThat(warehouses.toString()).contains("IN-BR-PAT-01", "Plot 12, Industrial Area", "Asia/Kolkata", "ORIGIN");
    }

    private Stock stock(int quantity) {
        String categoryId = catalog.category(CatalogFixtures.unique("Ops "), null).path("publicId").asText();
        String skuPrefix = CatalogFixtures.unique("OPS").toUpperCase();
        JsonNode product = catalog.activeProduct(CatalogFixtures.unique("Tilkut "), categoryId, List.of(), skuPrefix, "7.49");
        JsonNode variant = product.path("variants").get(0);
        String batchId = inventory.stockBatches(variant.path("publicId").asText(), new int[][]{{quantity, 300}}).getFirst();
        return new Stock(variant.path("publicId").asText(), variant.path("sku").asText(), batchId);
    }

    private int available(String batchId) {
        return jdbc.queryForObject("SELECT qty_available FROM stock_batches WHERE public_id = ?", Integer.class, batchId);
    }

    private record Stock(String variantId, String sku, String batchId) {
    }
}
