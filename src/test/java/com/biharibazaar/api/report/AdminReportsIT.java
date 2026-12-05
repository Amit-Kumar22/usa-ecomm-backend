package com.biharibazaar.api.report;

import com.biharibazaar.api.payment.gateway.GatewayRefund;
import com.biharibazaar.api.payment.domain.RefundStatus;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.biharibazaar.api.support.InventoryFixtures;
import com.biharibazaar.api.support.OrderFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

/**
 * Report numbers on fixed data: two paid orders and one unpaid order, moved to 3 February 2001, a day no
 * other test uses. One order is shipped with a courier bill in INR, the other partly refunded. Prices come
 * from the checkout fixtures: two units at 12.99 USD each, order total 73.15 USD; stock costs 100 INR a unit.
 */
class AdminReportsIT extends AbstractIntegrationTest {

    private static final String DAY = "2001-02-03";
    private static final String AT = DAY + " 15:00:00";
    private static final String RANGE = "?range=CUSTOM&from=" + DAY + "&to=" + DAY;

    @Autowired
    private JdbcTemplate jdbc;

    private String admin;
    private CheckoutFixtures shop;
    private OrderFixtures orders;
    private InventoryFixtures staff;

    @BeforeEach
    void setUp() {
        admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
        shop.settings();
        staff = new InventoryFixtures(api, admin);
        orders = new OrderFixtures(api, shop, paymentGateway, admin);
        orders.company();
        doAnswer(call -> new GatewayRefund(OrderFixtures.id("REF"), RefundStatus.COMPLETED, call.getArgument(1),
                call.getArgument(3), null)).when(paymentGateway).refund(any(), any(), any(), any(), any());
    }

    @Test
    void dashboardAndReportsAddUpOnFixedData() throws IOException {
        clearFixedDay();
        CheckoutFixtures.Item item = shop.item("12.99", 10);
        OrderFixtures.Order shipped = orders.ship(orders.pay(orders.order(shop.customer(), item)));
        OrderFixtures.Order refunded = orders.pay(orders.order(shop.customer(), item));
        OrderFixtures.Order unpaid = orders.order(shop.customer(), item);
        ApiClient.Response cost = api.put("/api/v1/warehouse/shipments/" + orders.shipment(shipped) + "/cost",
                Map.of("amount", "2400.00", "currency", "INR"), admin);
        assertThat(cost.status()).as(cost.raw()).isEqualTo(200);
        assertThat(cost.json().path("shipment").path("shippingCost").path("amount").asText()).isEqualTo("2400.00");
        ApiClient.Response refund = api.exchange(HttpMethod.POST, "/api/v1/admin/orders/" + refunded.id() + "/refunds",
                Map.of("amount", "10.00", "reason", "Late delivery"), admin,
                Map.of("Idempotency-Key", UUID.randomUUID().toString()));
        assertThat(refund.status()).as(refund.raw()).isIn(200, 201);
        moveToFixedDay(List.of(shipped.number(), refunded.number(), unpaid.number()));

        assertThat(report("gross-margin").errorCode()).isEqualTo("EXCHANGE_RATE_MISSING");
        ApiClient.Response rate = api.post("/api/v1/admin/exchange-rates",
                Map.of("rate", "80.00", "effectiveDate", "2001-01-01", "note", "Test rate"), admin);
        assertThat(rate.status()).as(rate.raw()).isEqualTo(201);
        assertThat(api.post("/api/v1/admin/exchange-rates", Map.of("rate", "81", "effectiveDate", "2001-01-01"), admin)
                .status()).isEqualTo(409);

        JsonNode dashboard = ok(api.get("/api/v1/admin/dashboard" + RANGE, admin)).json();
        assertThat(dashboard.path("orders").asLong()).isEqualTo(2);
        assertThat(dashboard.path("revenue").path("amount").asText()).isEqualTo("146.30");
        assertThat(dashboard.path("refunds").path("amount").asText()).isEqualTo("10.00");
        assertThat(dashboard.path("netRevenue").path("amount").asText()).isEqualTo("136.30");
        assertThat(dashboard.path("averageOrderValue").path("amount").asText()).isEqualTo("73.15");
        assertThat(dashboard.path("newCustomers").asLong()).isEqualTo(3);
        assertThat(dashboard.path("conversion").path("placed").asLong()).isEqualTo(3);
        assertThat(dashboard.path("conversion").path("paid").asLong()).isEqualTo(2);
        assertThat(dashboard.path("conversion").path("ratePercent").decimalValue()).isEqualByComparingTo("66.67");
        assertThat(dashboard.path("topProducts")).hasSize(1);
        assertThat(dashboard.path("topProducts").get(0).path("units").asLong()).isEqualTo(4);
        assertThat(dashboard.path("topProducts").get(0).path("revenue").path("amount").asText()).isEqualTo("51.96");
        assertThat(breakdown(dashboard.path("ordersByStatus"))).containsEntry("SHIPPED", 1L).containsEntry("PAID", 1L)
                .containsEntry("PENDING_PAYMENT", 1L);
        assertThat(breakdown(dashboard.path("ordersByState"))).containsExactlyEntriesOf(Map.of("NJ", 2L));
        assertThat(dashboard.path("stock").path("nearExpiryDays").asInt()).isPositive();

        JsonNode sales = report("sales").json();
        assertThat(sales.path("rows")).hasSize(2);
        assertThat(sales.path("totals").path("total").decimalValue()).isEqualByComparingTo("146.30");
        assertThat(sales.path("totals").path("refunded").decimalValue()).isEqualByComparingTo("10.00");
        assertThat(sales.path("totals").path("net").decimalValue()).isEqualByComparingTo("136.30");
        assertThat(sales.path("totals").path("itemsSubtotal").decimalValue()).isEqualByComparingTo("51.96");

        JsonNode products = report("product-sales").json().path("rows");
        assertThat(products).hasSize(1);
        assertThat(products.get(0).path("sku").asText()).isEqualTo(item.sku());
        assertThat(products.get(0).path("orders").asLong()).isEqualTo(2);
        assertThat(products.get(0).path("units").asLong()).isEqualTo(4);
        assertThat(products.get(0).path("net").decimalValue()).isEqualByComparingTo("51.96");

        // 4 units at 100 INR = 400 INR = 5.00 USD at 80 INR/USD.
        JsonNode margin = report("gross-margin").json().path("rows").get(0);
        assertThat(margin.path("revenue").decimalValue()).isEqualByComparingTo("51.96");
        assertThat(margin.path("costInr").decimalValue()).isEqualByComparingTo("400.00");
        assertThat(margin.path("costUsd").decimalValue()).isEqualByComparingTo("5.00");
        assertThat(margin.path("margin").decimalValue()).isEqualByComparingTo("46.96");
        assertThat(margin.path("marginPercent").decimalValue()).isEqualByComparingTo("90.38");
        assertThat(margin.path("costComplete").asText()).isEqualTo("Yes");

        // Charged 35.50 USD; the bill of 2400 INR is 30.00 USD.
        JsonNode parcel = report("shipping-cost").json().path("rows").get(0);
        assertThat(parcel.path("orderNumber").asText()).isEqualTo(shipped.number());
        assertThat(parcel.path("charged").decimalValue()).isEqualByComparingTo("35.50");
        assertThat(parcel.path("costUsd").decimalValue()).isEqualByComparingTo("30.00");
        assertThat(parcel.path("difference").decimalValue()).isEqualByComparingTo("5.50");

        JsonNode refunds = report("refunds").json();
        assertThat(refunds.path("rows")).hasSize(1);
        assertThat(refunds.path("rows").get(0).path("orderNumber").asText()).isEqualTo(refunded.number());
        assertThat(refunds.path("totals").path("completed").decimalValue()).isEqualByComparingTo("10.00");

        JsonNode export = report("gst-export").json();
        assertThat(export.path("rows")).hasSize(1);
        JsonNode line = export.path("rows").get(0);
        assertThat(line.path("invoiceNumber").asText()).isNotBlank();
        assertThat(line.path("hsCode").asText()).isEqualTo("190590");
        assertThat(line.path("quantity").asLong()).isEqualTo(2);
        assertThat(line.path("valueUsd").decimalValue()).isEqualByComparingTo("25.98");
        assertThat(line.path("valueInr").decimalValue()).isEqualByComparingTo("2078.40");
        assertThat(line.path("igst").decimalValue()).isEqualByComparingTo("0");

        assertThat(report("coupon-usage").json().path("rows")).isEmpty();

        // Now, not for the period: 8 on hand (2 shipped), 4 held for the other two orders, at 100 INR.
        JsonNode stock = StreamSupport.stream(ok(api.get("/api/v1/admin/reports/inventory-valuation", admin)).json()
                .path("rows").spliterator(), false).filter(row -> row.path("sku").asText().equals(item.sku()))
                .findFirst().orElseThrow();
        assertThat(stock.path("units").asLong()).isEqualTo(8);
        assertThat(stock.path("reserved").asLong()).isEqualTo(4);
        assertThat(stock.path("value").decimalValue()).isEqualByComparingTo("800.00");

        ResponseEntity<byte[]> csv = download("/api/v1/admin/reports/sales/export" + RANGE + "&format=CSV", admin);
        assertThat(csv.getStatusCode().value()).isEqualTo(200);
        assertThat(csv.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .contains("sales-" + DAY + "_" + DAY + ".csv");
        String text = new String(csv.getBody(), StandardCharsets.UTF_8);
        assertThat(text).startsWith("﻿Order,Paid at").contains(shipped.number()).contains("Total,").contains("146.30");

        ResponseEntity<byte[]> xlsx = download("/api/v1/admin/reports/product-sales/export" + RANGE, admin);
        assertThat(xlsx.getStatusCode().value()).isEqualTo(200);
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx.getBody()))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Product sales");
            assertThat(sheet.getRow(3).getCell(0).getStringCellValue()).isEqualTo("SKU");
            assertThat(sheet.getRow(4).getCell(0).getStringCellValue()).isEqualTo(item.sku());
            Row total = sheet.getRow(5);
            assertThat(total.getCell(0).getStringCellValue()).isEqualTo("Total");
            assertThat(total.getCell(7).getNumericCellValue()).isEqualTo(51.96);
        }

        String support = staff.staffToken("SUPPORT");
        assertThat(api.get("/api/v1/admin/dashboard", support).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/admin/reports/sales", support).status()).isEqualTo(403);
        assertThat(api.get("/api/v1/admin/reports/nope", admin).status()).isEqualTo(404);
        assertThat(api.get("/api/v1/admin/reports/sales?range=CUSTOM&from=" + DAY, admin).status()).isEqualTo(400);
    }

    @Test
    void reportsListAndRangesAreValidated() {
        JsonNode list = ok(api.get("/api/v1/admin/reports", admin)).json();
        assertThat(list).hasSize(8);
        assertThat(api.get("/api/v1/admin/dashboard?range=CUSTOM&from=2001-01-02&to=2001-01-01", admin).json()
                .path("fieldErrors").get(0).path("field").asText()).isEqualTo("to");
        assertThat(api.get("/api/v1/admin/dashboard?range=CUSTOM&from=2000-01-01&to=2001-12-31", admin).status())
                .isEqualTo(400);
        JsonNode today = ok(api.get("/api/v1/admin/dashboard", admin)).json();
        assertThat(today.path("from").asText()).isEqualTo(today.path("to").asText());
    }

    private ApiClient.Response report(String name) {
        return api.get("/api/v1/admin/reports/" + name + RANGE, admin);
    }

    private void clearFixedDay() {
        jdbc.update("DELETE FROM exchange_rates WHERE effective_date <= '2001-12-31'");
        jdbc.update("UPDATE orders SET created_at = UTC_TIMESTAMP(6), paid_at = IF(paid_at IS NULL, NULL, UTC_TIMESTAMP(6)) "
                + "WHERE created_at < '2002-01-01'");
        jdbc.update("UPDATE users SET created_at = UTC_TIMESTAMP(6) WHERE created_at < '2002-01-01'");
        jdbc.update("UPDATE shipments SET shipped_at = UTC_TIMESTAMP(6) WHERE shipped_at < '2002-01-01'");
        jdbc.update("UPDATE refunds SET created_at = UTC_TIMESTAMP(6) WHERE created_at < '2002-01-01'");
    }

    private void moveToFixedDay(List<String> orderNumbers) {
        String in = String.join(",", orderNumbers.stream().map(n -> "'" + n + "'").toList());
        jdbc.update("UPDATE users SET created_at = ? WHERE id IN (SELECT user_id FROM orders WHERE order_number IN (" + in
                + "))", AT);
        jdbc.update("UPDATE orders SET created_at = ?, paid_at = IF(paid_at IS NULL, NULL, ?) WHERE order_number IN (" + in
                + ")", AT, AT);
        jdbc.update("UPDATE shipments s JOIN orders o ON o.id = s.order_id SET s.shipped_at = ? WHERE o.order_number IN ("
                + in + ")", AT);
        jdbc.update("UPDATE refunds r JOIN orders o ON o.id = r.order_id SET r.created_at = ? WHERE o.order_number IN ("
                + in + ")", AT);
    }

    private static Map<String, Long> breakdown(JsonNode rows) {
        Map<String, Long> counts = new java.util.HashMap<>();
        rows.forEach(row -> counts.put(row.path("key").asText(), row.path("orders").asLong()));
        return counts;
    }

    private ResponseEntity<byte[]> download(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return restTemplate.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), byte[].class);
    }

    private static ApiClient.Response ok(ApiClient.Response response) {
        assertThat(response.status()).as(response.raw()).isEqualTo(200);
        return response;
    }
}
