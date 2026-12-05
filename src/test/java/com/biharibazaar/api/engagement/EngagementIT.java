package com.biharibazaar.api.engagement;

import com.biharibazaar.api.cart.service.CartReminderService;
import com.biharibazaar.api.common.outbox.OutboxDispatcher;
import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.biharibazaar.api.support.OrderFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.LinkedMultiValueMap;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * Reviews, back-in-stock alerts and cart reminders. Messages are mocked here; NotificationDeliveryIT sends them.
 */
class EngagementIT extends AbstractIntegrationTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3, 4, 5};

    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private OutboxDispatcher outbox;
    @Autowired
    private CartReminderService cartReminders;

    private String admin;
    private CheckoutFixtures shop;
    private OrderFixtures orders;

    @BeforeEach
    void setUp() {
        admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
        shop.settings();
        orders = new OrderFixtures(api, shop, paymentGateway, admin);
        orders.company();
        jdbc.update("UPDATE outbox_events SET next_attempt_at = NULL");
    }

    // ---------------------------------------------------------------- reviews

    @Test
    void onlyVerifiedBuyersCanReviewAndReviewsArePublicAfterApproval() {
        CheckoutFixtures.Item item = shop.item("12.99", 10);
        String slug = slug(item);
        String buyer = shop.customer();
        OrderFixtures.Order order = orders.ship(orders.pay(orders.order(buyer, item)));

        assertThat(eligibility(buyer, item).path("reason").asText()).isEqualTo("NOT_DELIVERED");
        assertThat(api.post("/api/v1/me/reviews", review(item, 5, List.of()), buyer).errorCode())
                .isEqualTo("REVIEW_NOT_ALLOWED");
        assertThat(api.post("/api/v1/me/reviews", review(item, 5, List.of()), shop.customer()).status()).isEqualTo(403);

        orders.deliver(order);
        assertThat(eligibility(buyer, item).path("eligible").asBoolean()).isTrue();
        assertThat(ok(api.get("/api/v1/me/reviewable-products", buyer)).raw()).contains(item.productId());

        String photoId = upload(buyer).path("photoId").asText();
        ApiClient.Response created = api.post("/api/v1/me/reviews", review(item, 5, List.of(photoId)), buyer);
        assertThat(created.status()).as(created.raw()).isEqualTo(201);
        String reviewId = created.json().path("reviewId").asText();
        assertThat(created.json().path("status").asText()).isEqualTo("PENDING");
        assertThat(api.post("/api/v1/me/reviews", review(item, 4, List.of()), buyer).errorCode())
                .isEqualTo("REVIEW_ALREADY_EXISTS");
        assertThat(eligibility(buyer, item).path("reason").asText()).isEqualTo("ALREADY_REVIEWED");
        assertThat(ok(api.get("/api/v1/me/reviewable-products", buyer)).raw()).doesNotContain(item.productId());

        // Pending: only the author sees it.
        assertThat(publicReviews(slug).path("totalElements").asLong()).isZero();
        assertThat(image("/api/v1/public/review-photos/" + photoId, null)).isEqualTo(404);
        assertThat(image("/api/v1/me/review-photos/" + photoId, buyer)).isEqualTo(200);

        JsonNode approved = ok(api.post("/api/v1/admin/reviews/" + reviewId + "/approve", null, admin)).json();
        assertThat(approved.path("status").asText()).isEqualTo("APPROVED");
        assertThat(approved.path("orderId").asText()).isEqualTo(order.id());
        verify(notificationService, times(1)).sendReviewModerated(any(), argThat(m -> m.reviewId().equals(reviewId)
                && m.approved()));
        ok(api.post("/api/v1/admin/reviews/" + reviewId + "/approve", null, admin));
        verify(notificationService, times(1)).sendReviewModerated(any(), argThat(m -> m.reviewId().equals(reviewId)));

        JsonNode visible = publicReviews(slug);
        assertThat(visible.path("totalElements").asLong()).isEqualTo(1);
        assertThat(visible.path("content").get(0).path("authorName").asText()).isEqualTo("Test C.");
        assertThat(visible.path("content").get(0).path("verifiedPurchase").asBoolean()).isTrue();
        assertThat(image("/api/v1/public/review-photos/" + photoId, null)).isEqualTo(200);
        JsonNode rating = ok(api.get("/api/v1/public/catalog/products/" + slug + "/rating", null)).json();
        assertThat(rating.path("average").decimalValue()).isEqualByComparingTo("5.0");
        assertThat(rating.path("count").asInt()).isEqualTo(1);
        assertThat(rating.path("distribution").path("5").asInt()).isEqualTo(1);
        JsonNode detail = ok(api.get("/api/v1/public/catalog/products/" + slug, null)).json();
        assertThat(detail.path("rating").path("count").asInt()).isEqualTo(1);

        // A second verified buyer; the average updates once approved.
        String second = shop.customer();
        orders.deliver(orders.ship(orders.pay(orders.order(second, item))));
        String secondId = ok(api.post("/api/v1/me/reviews", review(item, 2, List.of()), second)).json()
                .path("reviewId").asText();
        ok(api.post("/api/v1/admin/reviews/" + secondId + "/approve", null, admin));
        assertThat(ok(api.get("/api/v1/public/catalog/products/" + slug + "/rating", null)).json()
                .path("average").decimalValue()).isEqualByComparingTo("3.5");
        assertThat(publicReviews(slug + "/reviews?sort=LOWEST").path("content").get(0).path("rating").asInt())
                .isEqualTo(2);

        // Editing hides the review until it is approved again.
        JsonNode edited = ok(api.put("/api/v1/me/reviews/" + reviewId, review(item, 4, List.of()), buyer)).json();
        assertThat(edited.path("status").asText()).isEqualTo("PENDING");
        assertThat(edited.path("photos").size()).isZero();
        assertThat(publicReviews(slug).path("totalElements").asLong()).isEqualTo(1);
        assertThat(ok(api.get("/api/v1/public/catalog/products/" + slug + "/rating", null)).json()
                .path("average").decimalValue()).isEqualByComparingTo("2.0");

        ApiClient.Response rejected = api.post("/api/v1/admin/reviews/" + reviewId + "/reject",
                Map.of("reason", "Please leave out personal details."), admin);
        assertThat(rejected.json().path("status").asText()).as(rejected.raw()).isEqualTo("REJECTED");
        JsonNode mine = ok(api.get("/api/v1/me/reviews", buyer)).json().path("content").get(0);
        assertThat(mine.path("rejectionReason").asText()).isEqualTo("Please leave out personal details.");

        // Deleting removes it from the rating; the author may write again.
        ok(api.post("/api/v1/admin/reviews/" + secondId + "/reject", Map.of("reason", "Off topic"), admin));
        assertThat(ok(api.get("/api/v1/public/catalog/products/" + slug + "/rating", null)).json()
                .path("count").asInt()).isZero();
        assertThat(api.delete("/api/v1/me/reviews/" + reviewId, buyer).status()).isEqualTo(204);
        assertThat(api.get("/api/v1/admin/reviews/" + reviewId, admin).status()).isEqualTo(404);
        assertThat(api.post("/api/v1/me/reviews", review(item, 3, List.of()), buyer).status()).isEqualTo(201);
        assertThat(api.get("/api/v1/admin/reviews?status=PENDING&productId=" + item.productId(), admin).json()
                .path("totalElements").asLong()).isEqualTo(1);
    }

    @Test
    void reviewsCannotUseAnotherCustomersPhotoAndRequireModerationRights() {
        CheckoutFixtures.Item item = shop.item("12.99", 10);
        String buyer = shop.customer();
        orders.deliver(orders.ship(orders.pay(orders.order(buyer, item))));
        String strangerPhoto = upload(shop.customer()).path("photoId").asText();

        ApiClient.Response response = api.post("/api/v1/me/reviews", review(item, 5, List.of(strangerPhoto)), buyer);
        assertThat(response.status()).as(response.raw()).isEqualTo(400);
        assertThat(api.get("/api/v1/admin/reviews", buyer).status()).isEqualTo(403);
        assertThat(image("/api/v1/me/review-photos/" + strangerPhoto, buyer)).isEqualTo(404);
    }

    // ---------------------------------------------------------------- back in stock

    @Test
    void customersWaitingForAVariantAreToldOnceWhenStockArrives() {
        CheckoutFixtures.Item soldOut = shop.item("12.99", 0);
        String waiting = shop.customer();
        String alsoWaiting = shop.customer();

        ApiClient.Response alert = api.post("/api/v1/me/stock-alerts", Map.of("variantId", soldOut.variantId()), waiting);
        assertThat(alert.status()).as(alert.raw()).isEqualTo(201);
        assertThat(alert.json().path("stockStatus").asText()).isEqualTo("OUT_OF_STOCK");
        String alertId = alert.json().path("alertId").asText();
        assertThat(api.post("/api/v1/me/stock-alerts", Map.of("variantId", soldOut.variantId()), waiting).json()
                .path("alertId").asText()).isEqualTo(alertId);
        String cancelled = ok(api.post("/api/v1/me/stock-alerts", Map.of("variantId", soldOut.variantId()), alsoWaiting))
                .json().path("alertId").asText();
        assertThat(api.delete("/api/v1/me/stock-alerts/" + cancelled, alsoWaiting).status()).isEqualTo(204);

        CheckoutFixtures.Item inStock = shop.item("12.99", 5);
        assertThat(api.post("/api/v1/me/stock-alerts", Map.of("variantId", inStock.variantId()), waiting).errorCode())
                .isEqualTo("VARIANT_IN_STOCK");

        String batchId = jdbc.queryForObject("""
                SELECT b.public_id FROM stock_batches b JOIN product_variants v ON v.id = b.variant_id
                WHERE v.sku = ? ORDER BY b.id DESC LIMIT 1""", String.class, soldOut.sku());
        ApiClient.Response restocked = api.post("/api/v1/warehouse/stock-adjustments",
                Map.of("batchId", batchId, "quantityDelta", 5, "reason", "Found in recount"), admin);
        assertThat(restocked.json().path("status").asText()).as(restocked.raw()).isEqualTo("APPLIED");
        outbox.dispatchDue();

        verify(notificationService, times(1)).sendBackInStock(argThat(r -> r.userId() != null),
                argThat(back -> back.subscriptionId().equals(alertId)));
        verify(notificationService, never()).sendBackInStock(any(), argThat(back -> back.subscriptionId().equals(cancelled)));
        JsonNode mine = ok(api.get("/api/v1/me/stock-alerts", waiting)).json().path("content").get(0);
        assertThat(mine.path("status").asText()).isEqualTo("NOTIFIED");
        assertThat(mine.path("stockStatus").asText()).isNotEqualTo("OUT_OF_STOCK");

        // The event delivered again changes nothing.
        jdbc.update("UPDATE outbox_events SET published_at = NULL, next_attempt_at = UTC_TIMESTAMP(6) "
                + "WHERE event_type = 'VARIANT_RESTOCKED'");
        outbox.dispatchDue();
        verify(notificationService, times(1)).sendBackInStock(any(), argThat(back -> back.subscriptionId().equals(alertId)));
    }

    // ---------------------------------------------------------------- abandoned cart

    @Test
    void abandonedCartReminderNeedsConsentAndIsSentOncePerChange() {
        CheckoutFixtures.Item item = shop.item("12.99", 10);
        String consenting = ApiClient.uniqueEmail("cart-yes");
        String consentingToken = api.registerVerified(consenting).accessToken();
        ok(api.put("/api/v1/me/notification-preferences", Map.of("marketingEmails", true, "pushOrderUpdates", true,
                "pushMarketing", false, "smsOrderUpdates", false), consentingToken));
        String silent = ApiClient.uniqueEmail("cart-no");
        String silentToken = api.registerVerified(silent).accessToken();
        shop.add(consentingToken, item, 1);
        shop.add(silentToken, item, 1);
        idle(consenting, 7);
        idle(silent, 7);

        cartReminders.remindAbandonedCarts();
        cartReminders.remindAbandonedCarts();

        verify(notificationService, times(1)).sendAbandonedCart(argThat(r -> r.email().equals(consenting)),
                argThat(cart -> cart.lines().size() == 1 && cart.lines().get(0).quantity() == 1));
        verify(notificationService, never()).sendAbandonedCart(argThat(r -> r.email().equals(silent)), any());

        // A changed cart may be reminded again; one that is too old or too fresh is not.
        shop.add(consentingToken, item, 3);
        idle(consenting, 8);
        cartReminders.remindAbandonedCarts();
        verify(notificationService, times(2)).sendAbandonedCart(argThat(r -> r.email().equals(consenting)), any());
        clearInvocations(notificationService);
        shop.add(consentingToken, item, 2);
        idle(consenting, 100);
        cartReminders.remindAbandonedCarts();
        shop.add(consentingToken, item, 1);
        cartReminders.remindAbandonedCarts();
        verify(notificationService, never()).sendAbandonedCart(argThat(r -> r.email().equals(consenting)), any());
    }

    // ---------------------------------------------------------------- helpers

    private void idle(String email, int hours) {
        jdbc.update("UPDATE carts c JOIN users u ON u.id = c.user_id SET c.last_activity_at = "
                + "DATE_SUB(UTC_TIMESTAMP(6), INTERVAL ? HOUR) WHERE u.email = ?", hours, email);
    }

    private String slug(CheckoutFixtures.Item item) {
        return jdbc.queryForObject("SELECT slug FROM products WHERE public_id = ?", String.class, item.productId());
    }

    private JsonNode eligibility(String token, CheckoutFixtures.Item item) {
        return ok(api.get("/api/v1/me/reviews/eligibility?productId=" + item.productId(), token)).json();
    }

    private JsonNode publicReviews(String slugAndQuery) {
        String path = slugAndQuery.contains("/") ? slugAndQuery : slugAndQuery + "/reviews";
        return ok(api.get("/api/v1/public/catalog/products/" + path, null)).json();
    }

    private static Map<String, Object> review(CheckoutFixtures.Item item, int rating, List<String> photoIds) {
        return Map.of("productId", item.productId(), "rating", rating, "title", "Tastes like home",
                "body", "Crisp and well packed.", "photoIds", photoIds);
    }

    private JsonNode upload(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        LinkedMultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource(PNG) {
            @Override
            public String getFilename() {
                return "photo.png";
            }
        });
        ResponseEntity<String> response = restTemplate.exchange("/api/v1/me/review-photos", HttpMethod.POST,
                new HttpEntity<>(form, headers), String.class);
        assertThat(response.getStatusCode().value()).as(response.getBody()).isEqualTo(201);
        try {
            return objectMapper.readTree(response.getBody());
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    private int image(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return restTemplate.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), byte[].class)
                .getStatusCode().value();
    }

    private static ApiClient.Response ok(ApiClient.Response response) {
        assertThat(response.status()).as(response.raw()).isIn(200, 201, 204);
        return response;
    }
}
