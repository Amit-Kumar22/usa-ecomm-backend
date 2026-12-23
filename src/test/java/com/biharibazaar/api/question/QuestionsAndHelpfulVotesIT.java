package com.biharibazaar.api.question;

import com.biharibazaar.api.support.AbstractIntegrationTest;
import com.biharibazaar.api.support.ApiClient;
import com.biharibazaar.api.support.CatalogFixtures;
import com.biharibazaar.api.support.CheckoutFixtures;
import com.biharibazaar.api.support.OrderFixtures;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class QuestionsAndHelpfulVotesIT extends AbstractIntegrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private String admin;
    private CheckoutFixtures shop;

    @BeforeEach
    void setUp() {
        admin = api.login(BOOTSTRAP_ADMIN_EMAIL, BOOTSTRAP_ADMIN_PASSWORD).accessToken();
        shop = new CheckoutFixtures(api, new CatalogFixtures(api, restTemplate, jdbc, admin), admin);
        shop.settings();
    }

    @Test
    void questionsArePublicOnceAnsweredAndTheAskerIsTold() {
        CheckoutFixtures.Item item = shop.item("9.99", 10);
        String slug = slug(item);
        String asker = shop.customer();

        assertThat(api.post("/api/v1/me/questions", Map.of("productId", item.productId(), "question",
                "Is this made with jaggery?"), null).status()).isEqualTo(401);
        assertThat(api.post("/api/v1/me/questions", Map.of("productId", item.productId(), "question", "Sweet?"), asker)
                .status()).isEqualTo(400);
        ApiClient.Response asked = api.post("/api/v1/me/questions", Map.of("productId", item.productId(),
                "question", "Is this made with jaggery or sugar?"), asker);
        assertThat(asked.status()).as(asked.raw()).isEqualTo(201);
        String questionId = asked.json().path("questionId").asText();
        assertThat(asked.json().path("status").asText()).isEqualTo("PENDING");
        assertThat(api.get("/api/v1/public/catalog/products/" + slug + "/questions", null).json().path("content")).isEmpty();

        ApiClient.Response pending = api.get("/api/v1/admin/questions?status=PENDING&productId=" + item.productId(), admin);
        assertThat(pending.json().path("content").get(0).path("questionId").asText()).isEqualTo(questionId);
        assertThat(pending.json().path("content").get(0).path("authorEmail").asText()).contains("@");

        ApiClient.Response answered = api.post("/api/v1/admin/questions/" + questionId + "/answer",
                Map.of("answer", "Jaggery only."), admin);
        assertThat(answered.status()).as(answered.raw()).isEqualTo(200);
        api.post("/api/v1/admin/questions/" + questionId + "/answer", Map.of("answer", "Jaggery only, no sugar."), admin);
        verify(notificationService, times(1)).sendQuestionAnswered(any(), argThat(a -> a.questionId().equals(questionId)));

        JsonNode publicQuestion = api.get("/api/v1/public/catalog/products/" + slug + "/questions", null).json()
                .path("content").get(0);
        assertThat(publicQuestion.path("answer").asText()).isEqualTo("Jaggery only, no sugar.");
        assertThat(publicQuestion.has("authorEmail")).isFalse();
        assertThat(api.get("/api/v1/me/questions", asker).json().path("content").get(0).path("status").asText())
                .isEqualTo("ANSWERED");

        ApiClient.Response rejected = api.post("/api/v1/admin/questions/" + questionId + "/reject",
                Map.of("reason", "Duplicate"), admin);
        assertThat(rejected.json().path("status").asText()).isEqualTo("REJECTED");
        assertThat(api.get("/api/v1/public/catalog/products/" + slug + "/questions", null).json().path("content")).isEmpty();
        assertThat(api.get("/api/v1/me/questions", asker).json().path("content").get(0).path("rejectionReason").asText())
                .isEqualTo("Duplicate");

        assertThat(api.delete("/api/v1/me/questions/" + questionId, shop.customer()).status()).isEqualTo(404);
        assertThat(api.delete("/api/v1/me/questions/" + questionId, asker).status()).isEqualTo(204);
        assertThat(api.get("/api/v1/admin/questions/" + questionId, admin).status()).isEqualTo(404);
        assertThat(api.get("/api/v1/admin/questions", asker).status()).isEqualTo(403);
    }

    @Test
    void helpfulVotesCountOncePerCustomerAndSortReviews() {
        CheckoutFixtures.Item item = shop.item("12.99", 20);
        String slug = slug(item);
        OrderFixtures orders = new OrderFixtures(api, shop, paymentGateway, admin);
        orders.company();
        String author = shop.customer();
        orders.deliver(orders.ship(orders.pay(orders.order(author, item))));
        String reviewId = api.post("/api/v1/me/reviews", Map.of("productId", item.productId(), "rating", 5,
                "title", "Tastes like home", "body", "Crisp and well packed.", "photoIds", List.of()), author)
                .json().path("reviewId").asText();
        assertThat(api.put("/api/v1/me/helpful-reviews/" + reviewId, null, shop.customer()).status())
                .as("not approved yet").isEqualTo(404);
        api.post("/api/v1/admin/reviews/" + reviewId + "/approve", null, admin);

        assertThat(api.put("/api/v1/me/helpful-reviews/" + reviewId, null, author).status()).isEqualTo(422);
        String voter = shop.customer();
        assertThat(api.put("/api/v1/me/helpful-reviews/" + reviewId, null, voter).status()).isEqualTo(204);
        assertThat(api.put("/api/v1/me/helpful-reviews/" + reviewId, null, voter).status()).isEqualTo(204);
        api.put("/api/v1/me/helpful-reviews/" + reviewId, null, shop.customer());
        assertThat(helpful(slug)).isEqualTo(2);
        assertThat(api.get("/api/v1/me/helpful-reviews?product=" + slug, voter).json().get(0).asText()).isEqualTo(reviewId);

        assertThat(api.delete("/api/v1/me/helpful-reviews/" + reviewId, voter).status()).isEqualTo(204);
        assertThat(api.delete("/api/v1/me/helpful-reviews/" + reviewId, voter).status()).isEqualTo(204);
        assertThat(helpful(slug)).isEqualTo(1);
        assertThat(api.get("/api/v1/public/catalog/products/" + slug + "/reviews?sort=MOST_HELPFUL", null).status())
                .isEqualTo(200);
    }

    private int helpful(String slug) {
        return api.get("/api/v1/public/catalog/products/" + slug + "/reviews", null).json().path("content").get(0)
                .path("helpfulCount").asInt();
    }

    private String slug(CheckoutFixtures.Item item) {
        return jdbc.queryForObject("SELECT slug FROM products WHERE public_id = ?", String.class, item.productId());
    }
}
