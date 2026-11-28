package com.biharibazaar.api.procurement;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.ApiClient.Response;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.InventoryFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Acceptance: PO -> GRN -> QC -> stock visible on the product page.
 */
class ProcurementFlowIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private String adminToken;
    private CatalogFixtures catalog;
    private InventoryFixtures inventory;

    @BeforeEach
    void setUp() {
        adminToken = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        catalog = new CatalogFixtures(api, restTemplate, jdbc, adminToken);
        inventory = new InventoryFixtures(api, adminToken);
    }

    @Test
    void purchaseOrderToGoodsReceiptToQcMakesStockSellable() {
        String categoryId = catalog.category(CatalogFixtures.unique("Procure "), null).path("publicId").asText();
        String sku = CatalogFixtures.unique("PRC").toUpperCase();
        JsonNode product = catalog.activeProduct(CatalogFixtures.unique("Sattu "), categoryId, List.of(), sku, "6.49");
        String slug = product.path("slug").asText();
        String variantId = product.path("variants").get(0).path("publicId").asText();
        String variantSku = product.path("variants").get(0).path("sku").asText();
        assertThat(api.get("/api/v1/public/catalog/products/" + slug, null).json().path("stockStatus").asText())
                .isEqualTo("OUT_OF_STOCK");

        String supplierId = inventory.supplier();

        Response draft = api.post("/api/v1/admin/procurement/purchase-orders", Map.of("supplierId", supplierId,
                "expectedDate", InventoryFixtures.today().plusDays(5).toString(),
                "items", List.of(Map.of("variantId", variantId, "quantity", 200, "unitCost", "120.00"))), adminToken);
        assertThat(draft.status()).as(draft.raw()).isEqualTo(201);
        assertThat(draft.json().path("status").asText()).isEqualTo("DRAFT");
        assertThat(draft.json().path("poNumber").asText()).matches("PO-\\d{4}-\\d{6}");
        assertThat(draft.json().path("total").path("amount").asText()).isEqualTo("24000.00");
        assertThat(draft.json().path("total").path("currency").asText()).isEqualTo("INR");
        assertThat(draft.json().path("warehouseCode").asText()).isEqualTo("IN-BR-PAT-01");
        String poId = draft.json().path("publicId").asText();

        String staff = inventory.staffToken("WAREHOUSE_STAFF");
        Response notSent = inventory.receive(staff, draft.json(), 10, "X1", InventoryFixtures.today().plusDays(120));
        assertThat(notSent.status()).isEqualTo(422);

        JsonNode sent = api.post("/api/v1/admin/procurement/purchase-orders/" + poId + "/send", null, adminToken).json();
        assertThat(sent.path("status").asText()).isEqualTo("SENT");
        Response editAfterSend = api.put("/api/v1/admin/procurement/purchase-orders/" + poId, Map.of("supplierId", supplierId,
                "items", List.of(Map.of("variantId", variantId, "quantity", 1, "unitCost", "1.00"))), adminToken);
        assertThat(editAfterSend.status()).isEqualTo(422);

        Response grn = inventory.receive(staff, sent, 120, "SAT-2611-A", InventoryFixtures.today().plusDays(120));
        assertThat(grn.status()).as(grn.raw()).isEqualTo(201);
        assertThat(grn.json().path("grnNumber").asText()).matches("GRN-\\d{4}-\\d{6}");
        assertThat(grn.json().path("purchaseOrderStatus").asText()).isEqualTo("PARTIALLY_RECEIVED");
        JsonNode batch = grn.json().path("batches").get(0);
        assertThat(batch.path("qcStatus").asText()).isEqualTo("PENDING");
        assertThat(batch.path("sellable").asBoolean()).isFalse();
        assertThat(batch.path("unitCost").path("amount").asText()).isEqualTo("120.00");
        assertThat(api.get("/api/v1/public/catalog/products/" + slug, null).json().path("stockStatus").asText())
                .isEqualTo("OUT_OF_STOCK");

        Response overReceipt = inventory.receive(staff, sent, 100, "SAT-2611-B", InventoryFixtures.today().plusDays(120));
        assertThat(overReceipt.status()).isEqualTo(400);
        assertThat(overReceipt.json().path("fieldErrors").get(0).path("code").asText()).isEqualTo("OverReceipt");

        Response duplicateBatch = inventory.receive(staff, sent, 10, "SAT-2611-A", InventoryFixtures.today().plusDays(120));
        assertThat(duplicateBatch.status()).isEqualTo(409);
        assertThat(duplicateBatch.errorCode()).isEqualTo("BATCH_ALREADY_EXISTS");

        Response qc = api.post("/api/v1/warehouse/batches/" + batch.path("publicId").asText() + "/qc",
                Map.of("result", "PASSED", "notes", "Packaging and moisture OK"), staff);
        assertThat(qc.status()).as(qc.raw()).isEqualTo(200);
        assertThat(qc.json().path("sellable").asBoolean()).isTrue();

        JsonNode detail = api.get("/api/v1/public/catalog/products/" + slug, null).json();
        assertThat(detail.path("stockStatus").asText()).isEqualTo("IN_STOCK");
        assertThat(api.get("/api/v1/public/catalog/products?inStock=true&q=" + product.path("name").asText()
                .split(" ")[1], null).json().path("totalElements").asLong()).isEqualTo(1);

        Response rest = inventory.receive(staff, sent, 80, "SAT-2611-B", InventoryFixtures.today().plusDays(150));
        assertThat(rest.json().path("purchaseOrderStatus").asText()).isEqualTo("RECEIVED");
        assertThat(api.post("/api/v1/admin/procurement/purchase-orders/" + poId + "/cancel", Map.of("reason", "late"),
                adminToken).status()).isEqualTo(422);

        Response lookup = api.get("/api/v1/warehouse/stock?sku=" + variantSku, staff);
        assertThat(lookup.status()).as(lookup.raw()).isEqualTo(200);
        assertThat(lookup.json().path("summary").path("onHand").asLong()).isEqualTo(200);
        assertThat(lookup.json().path("summary").path("sellable").asLong()).isEqualTo(120);
        assertThat(lookup.json().path("batches")).hasSize(2);

        Response movements = api.get("/api/v1/admin/inventory/movements?type=RECEIPT&sku=" + variantSku, adminToken);
        assertThat(movements.json().path("totalElements").asLong()).isEqualTo(2);
        assertThat(movements.json().path("content").get(0).path("referenceType").asText()).isEqualTo("GOODS_RECEIPT");

        JsonNode po = api.get("/api/v1/admin/procurement/purchase-orders/" + poId, adminToken).json();
        assertThat(po.path("items").get(0).path("qtyReceived").asInt()).isEqualTo(200);
        assertThat(po.path("receipts")).hasSize(2);
    }

    @Test
    void supplierBankDetailsAreEncryptedAndMasked() {
        String supplierId = inventory.supplier();

        JsonNode supplier = api.get("/api/v1/admin/procurement/suppliers/" + supplierId, adminToken).json();
        assertThat(supplier.path("code").asText()).matches("SUP-\\d{4}-\\d{6}");
        assertThat(supplier.path("bankDetails").path("accountNumber").asText()).isEqualTo("*******6789");
        assertThat(supplier.path("bankDetails").path("ifsc").asText()).isEqualTo("SBIN0001234");

        String stored = jdbc.queryForObject("SELECT bank_details FROM suppliers WHERE public_id = ?", String.class, supplierId);
        assertThat(stored).startsWith("v1:").doesNotContain("30123456789", "Sunita", "SBIN");

        Response revealed = api.get("/api/v1/admin/procurement/suppliers/" + supplierId + "/bank-details", adminToken);
        assertThat(revealed.json().path("accountNumber").asText()).isEqualTo("30123456789");

        Map<String, Object> update = new HashMap<>();
        update.put("name", "Renamed SHG");
        update.put("rating", 4);
        assertThat(api.put("/api/v1/admin/procurement/suppliers/" + supplierId, update, adminToken).status()).isEqualTo(200);
        assertThat(api.get("/api/v1/admin/procurement/suppliers/" + supplierId + "/bank-details", adminToken)
                .json().path("accountNumber").asText()).isEqualTo("30123456789");

        String admin = inventory.staffToken("ADMIN");
        assertThat(api.get("/api/v1/admin/procurement/suppliers/" + supplierId, admin).status()).isEqualTo(200);
        assertThat(api.get("/api/v1/admin/procurement/suppliers/" + supplierId + "/bank-details", admin).status())
                .isEqualTo(403);

        Map<String, Object> badGstin = new HashMap<>(update);
        badGstin.put("gstin", "NOT-A-GSTIN");
        assertThat(api.post("/api/v1/admin/procurement/suppliers", badGstin, adminToken).status()).isEqualTo(400);
    }

    @Test
    void rolesAreEnforced() {
        String customer = api.registerVerified(ApiClient.uniqueEmail("buyer")).accessToken();
        assertThat(api.get("/api/v1/warehouse/stock?sku=X", customer).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/admin/procurement/suppliers", customer).status()).isEqualTo(403);

        String staff = inventory.staffToken("WAREHOUSE_STAFF");
        assertThat(api.get("/api/v1/admin/procurement/suppliers", staff).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/admin/inventory/stock", staff).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/warehouse/purchase-orders?status=SENT", staff).status()).isEqualTo(200);

        String support = inventory.staffToken("SUPPORT");
        assertThat(api.get("/api/v1/warehouse/stock?sku=X", support).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/admin/inventory/stock", support).status()).isEqualTo(403);
    }
}
