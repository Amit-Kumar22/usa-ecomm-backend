package com.biharibazaar.api.support;

import com.biharibazaar.api.support.ApiClient.Response;
import com.fasterxml.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Drives procurement through the API: supplier, purchase order, goods receipt and QC.
 */
public class InventoryFixtures {

    public static final ZoneId INDIA = ZoneId.of("Asia/Kolkata");

    private final ApiClient api;
    private final String adminToken;

    public InventoryFixtures(ApiClient api, String adminToken) {
        this.api = api;
        this.adminToken = adminToken;
    }

    public static LocalDate today() {
        return LocalDate.now(INDIA);
    }

    public String supplier() {
        Map<String, Object> bank = Map.of("accountHolderName", "Sunita Devi", "bankName", "State Bank of India",
                "accountNumber", "30123456789", "ifsc", "SBIN0001234");
        Map<String, Object> body = new HashMap<>();
        body.put("name", CatalogFixtures.unique("Gaya SHG "));
        body.put("contactPerson", "Sunita Devi");
        body.put("phone", "+919876543210");
        body.put("city", "Gaya");
        body.put("state", "Bihar");
        body.put("postalCode", "823001");
        body.put("fssaiLicenseNo", "10423010000123");
        body.put("bankDetails", bank);
        Response response = api.post("/api/v1/admin/procurement/suppliers", body, adminToken);
        assertThat(response.status()).as(response.raw()).isEqualTo(201);
        return response.json().path("publicId").asText();
    }

    /**
     * A SENT purchase order for one variant.
     */
    public JsonNode sentPurchaseOrder(String supplierId, String variantId, int quantity, String unitCost) {
        Response created = api.post("/api/v1/admin/procurement/purchase-orders", Map.of("supplierId", supplierId,
                "items", List.of(Map.of("variantId", variantId, "quantity", quantity, "unitCost", unitCost))), adminToken);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        Response sent = api.post("/api/v1/admin/procurement/purchase-orders/" + created.json().path("publicId").asText()
                + "/send", null, adminToken);
        assertThat(sent.status()).as(sent.raw()).isEqualTo(200);
        return sent.json();
    }

    public Response receive(String token, JsonNode purchaseOrder, int quantity, String batchNo, LocalDate expiry) {
        String itemId = purchaseOrder.path("items").get(0).path("publicId").asText();
        Map<String, Object> line = new HashMap<>();
        line.put("purchaseOrderItemId", itemId);
        line.put("quantity", quantity);
        line.put("batchNo", batchNo);
        line.put("manufacturingDate", today().minusDays(2).toString());
        line.put("expiryDate", expiry == null ? null : expiry.toString());
        return api.post("/api/v1/warehouse/goods-receipts", Map.of("purchaseOrderId",
                purchaseOrder.path("publicId").asText(), "lines", List.of(line)), token);
    }

    public String qcPassed(String token, String batchId) {
        Response qc = api.post("/api/v1/warehouse/batches/" + batchId + "/qc", Map.of("result", "PASSED"), token);
        assertThat(qc.status()).as(qc.raw()).isEqualTo(200);
        return batchId;
    }

    /**
     * Receives one QC-passed batch per entry (quantity, days until expiry) and returns their public ids in order.
     */
    public List<String> stockBatches(String variantId, int[][] quantityAndExpiryDays) {
        String supplierId = supplier();
        List<String> batchIds = new ArrayList<>();
        for (int[] spec : quantityAndExpiryDays) {
            JsonNode po = sentPurchaseOrder(supplierId, variantId, spec[0], "100.00");
            Response grn = receive(adminToken, po, spec[0], CatalogFixtures.unique("B-"), today().plusDays(spec[1]));
            assertThat(grn.status()).as(grn.raw()).isEqualTo(201);
            batchIds.add(qcPassed(adminToken, grn.json().path("batches").get(0).path("publicId").asText()));
        }
        return batchIds;
    }

    public String staffToken(String role) {
        String email = ApiClient.uniqueEmail(role.toLowerCase().replace('_', '-'));
        Response created = api.post("/api/v1/admin/users", Map.of("email", email, "fullName", "Staff " + role,
                "roles", List.of(role)), adminToken);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        assertThat(api.post("/api/v1/auth/reset-password", Map.of("token", api.capturedStaffInviteToken(email),
                "newPassword", "Staff!Passw0rd1")).status()).isEqualTo(204);
        return api.login(email, "Staff!Passw0rd1").accessToken();
    }
}
