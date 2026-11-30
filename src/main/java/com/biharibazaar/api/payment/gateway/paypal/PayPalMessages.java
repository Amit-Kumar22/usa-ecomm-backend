package com.biharibazaar.api.payment.gateway.paypal;

import com.biharibazaar.api.common.money.Money;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;

import java.math.BigDecimal;
import java.util.List;

/**
 * JSON bodies of the PayPal REST APIs; only the fields we use.
 */
final class PayPalMessages {

    private PayPalMessages() {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record TokenResponse(String accessToken, long expiresIn) {

        /** Leaves out the token. */
        @Override
        public String toString() {
            return "TokenResponse[expiresIn=" + expiresIn + "]";
        }
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record ErrorResponse(String name, String error, String debugId, List<Detail> details) {

        record Detail(String issue) {
        }
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Amount(String currencyCode, String value) {

        static Amount of(Money money) {
            return new Amount(money.currency(), money.toMajor().toPlainString());
        }

        Money toMoney() {
            return Money.ofMajor(new BigDecimal(value), currencyCode);
        }
    }

    record Link(String href, String rel) {
    }

    // ---------------------------------------------------------------- create order

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record CreateOrder(String intent, List<PurchaseUnitRequest> purchaseUnits, PaymentSource paymentSource) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record PurchaseUnitRequest(String referenceId, String customId, String invoiceId, AmountWithBreakdown amount,
                               List<Item> items, Shipping shipping) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record AmountWithBreakdown(String currencyCode, String value, Breakdown breakdown) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Breakdown(Amount itemTotal, Amount shipping, Amount handling, Amount taxTotal, Amount discount) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Item(String name, String sku, String quantity, Amount unitAmount, Amount tax, String category) {
    }

    record Shipping(String type, Name name, Address address) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Name(String fullName) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record Address(@JsonProperty("address_line_1") String line1, @JsonProperty("address_line_2") String line2,
                   @JsonProperty("admin_area_2") String city, @JsonProperty("admin_area_1") String state,
                   @JsonProperty("postal_code") String postalCode, @JsonProperty("country_code") String countryCode) {
    }

    record PaymentSource(PayPalWallet paypal) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record PayPalWallet(ExperienceContext experienceContext, String emailAddress, String accountId) {

        /** Leaves out the payer's details. */
        @Override
        public String toString() {
            return "PayPalWallet[...]";
        }
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record ExperienceContext(String brandName, String shippingPreference, String userAction, String returnUrl,
                             String cancelUrl) {
    }

    // ---------------------------------------------------------------- order and capture

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Order(String id, String status, List<PurchaseUnit> purchaseUnits, Payer payer, PaymentSource paymentSource,
                 List<Link> links) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record PurchaseUnit(String customId, Payments payments) {
    }

    record Payments(List<Capture> captures) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Capture(String id, String status, StatusDetails statusDetails, Amount amount, String customId) {
    }

    record StatusDetails(String reason) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Payer(String payerId, String emailAddress) {

        /** Leaves out the payer's email. */
        @Override
        public String toString() {
            return "Payer[payerId=" + payerId + "]";
        }
    }

    // ---------------------------------------------------------------- refunds and webhooks

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record RefundRequest(Amount amount, String customId, String noteToPayer) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record Refund(String id, String status, StatusDetails statusDetails, Amount amount, String customId, List<Link> links) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record VerificationResponse(String verificationStatus) {
    }
}
