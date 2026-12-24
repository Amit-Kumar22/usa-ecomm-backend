package com.biharibazaar.api.config;

import com.biharibazaar.api.common.error.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.springdoc.core.customizers.GlobalOpenApiCustomizer;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Makes Swagger UI show realistic sample requests and responses instead of {@code "string"} and {@code 0}.
 * <ul>
 *   <li>Every schema property that has no {@code @Schema(example)} gets one, chosen from its name, type and
 *       the schema it sits in (an explicit annotation always wins).</li>
 *   <li>Error responses (4xx/5xx) are documented as the RFC 7807 problem document the API really returns.
 *       Springdoc otherwise copies the success body onto them.</li>
 *   <li>An operation whose success response went missing (a class-level {@code @ApiResponses} hides the
 *       default 200) gets its 200 back.</li>
 * </ul>
 * Documentation only: nothing here changes how requests are handled.
 */
@Component
public class OpenApiExamples implements GlobalOpenApiCustomizer {

    static final String PROBLEM_SCHEMA = "Problem";
    static final String PROBLEM_MEDIA_TYPE = "application/problem+json";

    private static final String NOW = "2026-12-24T10:30:00Z";
    private static final String LATER = "2027-01-24T10:30:00Z";
    private static final String EARLIER = "2026-12-20T09:15:00Z";
    private static final Pattern ERROR_CODE_TEXT = Pattern.compile("[A-Z][A-Z0-9_]+");

    /** Exact property names. Checked first. */
    private static final Map<String, Object> BY_NAME = new LinkedHashMap<>();
    /** Words for the items of a string array, keyed by the array's name. */
    private static final Map<String, Object> ARRAY_ITEMS = new LinkedHashMap<>();
    /** Suppliers, warehouses and the company are in India, so their addresses are too. */
    private static final Map<String, Object> INDIA = Map.of(
            "addressLine1", "Chand Chaura, near Vishnupad Mandir", "addressLine2", "Ward 12",
            "line1", "Chand Chaura, near Vishnupad Mandir", "line2", "Ward 12", "city", "Gaya", "state", "Bihar",
            "postalCode", "823001", "zip", "823001", "email", "orders@didikitchen.in", "phone", "+919876543210");
    private static final Set<String> FALSE_BOOLEANS = Set.of(
            "deleted", "expired", "vacant", "privateMailbox", "wouldBeRejected", "fragile", "override", "dryRun",
            "outOfStock", "retryable", "read", "picked", "priorNoticeRequired", "customerPaysReturnShipping",
            "firstOrderOnly", "confirming", "usesPeriod", "hasLabel", "freeShippingApplied", "applied",
            "live", "settlesOrder", "marketingOptIn", "pushMarketing", "smsOrderUpdates", "requireDeliverable",
            "restoreOnFullRefund", "useStoreCredit", "sendEmail", "changed", "business", "disabled", "locked",
            "blocked", "isDefault", "defaultAddress", "giftWrap");

    static {
        // Paging envelope
        put("page", 0); put("size", 20); put("totalElements", 42L); put("totalPages", 3); put("number", 1);
        // Ids and codes
        put("orderNumber", "ORD-2026-000123"); put("poNumber", "PO-2026-000012"); put("grnNumber", "GRN-2026-000007");
        put("sku", "THK-500G"); put("barcode", "8901234567890"); put("slug", "gaya-thekua"); put("productSlug", "gaya-thekua");
        put("batchNo", "THK-2612-A"); put("couponCode", "WELCOME10"); put("code", "WELCOME10"); put("hsCode", "190590");
        put("warehouseCode", "IN-BR-GAY-01"); put("trackingNumber", "1Z999AA10123456784"); put("returnTracking", "9400111899223197428490");
        put("confirmationNumber", "PN-2026-48213"); put("priorNoticeNumber", "PN-2026-48213");
        put("paypalOrderId", "5O190127TN364715T"); put("paypalCaptureId", "3C679366HH908993F"); put("payerId", "QYR5Z8XDVJNXQ");
        put("cardLast4", "4242"); put("key", "free-shipping-threshold"); put("traceId", "4bf92f3577b34da6a3ce929d0e0e4736");
        put("token", "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIuLi4ifQ.sig"); put("idToken", "eyJhbGciOiJSUzI1NiIsImtpZCI6Ii4uLiJ9...");
        put("deviceId", "c2f1a0e4-ios-iphone15"); put("appVersion", "1.4.0"); put("gstin", "10AABCB1234M1Z5");
        put("fssaiLicenseNo", "10423010000123"); put("fdaRegistrationNo", "18374920561"); put("iec", "0516901234");
        put("ifsc", "SBIN0000152"); put("ipAddress", "203.0.113.24"); put("requestMethod", "PUT");
        put("requestPath", "/api/v1/admin/catalog/products/0b6f6c1e-2a8d-4f0a-9c4e-5f1f7a2b3c4d");
        put("userAgent", "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_5) AppleWebKit/605.1.15");
        // Catalogue
        put("productName", "Gaya Thekua"); put("variantName", "500 g pack"); put("categoryName", "Sweets & Snacks");
        put("boxName", "Box M"); put("brand", "Didi Kitchen"); put("title", "Chhath Puja specials");
        put("subtitle", "Handmade sweets from Gaya, shipped to the USA");
        put("description", "Crunchy jaggery-wheat cookies fried in ghee, made by a women's self-help group in Gaya.");
        put("shortDescription", "Crunchy jaggery-wheat cookies, fried in ghee");
        put("seoTitle", "Gaya Thekua 500 g | Bihari Bazaar"); put("seoDescription", "Authentic handmade Thekua from Gaya, Bihar. Ships to the USA.");
        put("ingredients", "Wheat flour, jaggery, ghee, coconut, fennel seeds"); put("storageInstructions", "Store in a cool, dry place. Keep the pack sealed.");
        put("originPlace", "Gaya, Bihar"); put("originStory", "Made every Chhath by the women of Didi Kitchen in Gaya.");
        put("countryOfOrigin", "IN"); put("altText", "Gaya Thekua on a brass plate"); put("colour", "Maroon"); put("colourHex", "#8B1A2B");
        put("label", "7–12 business days"); put("link", "/products/gaya-thekua"); put("linkTarget", "/collections/chhath-special");
        put("shelfLifeDays", 60); put("netWeightG", 500); put("shippingWeightG", 620); put("grossWeightG", 1450);
        put("boxWeightG", 180); put("itemsWeightG", 1240); put("chargeableWeightG", 1500); put("volumetricWeightG", 1500);
        put("lengthMm", 250); put("widthMm", 180); put("heightMm", 90); put("maxQtyPerOrder", 10); put("sortOrder", 1);
        put("popularityScore", 87); put("variantCount", 2); put("sizeBytes", 245760); put("veg", true);
        // Reviews, questions, content
        put("rating", 5); put("comment", "Crisp, not too sweet, and it arrived well packed.");
        put("body", "Crisp, not too sweet, and it arrived well packed."); put("question", "Is this thekua made with jaggery or sugar?");
        put("answer", "Jaggery only, no refined sugar."); put("authorName", "Asha K."); put("subject", "Your order ORD-2026-000123 has shipped");
        put("message", "Your order is on its way."); put("instructions", "Pack the item in its original box and attach the return label.");
        // People and contact
        put("name", "Gaya Thekua"); put("fullName", "Asha Kumari"); put("customerName", "Asha Kumari"); put("recipientName", "Asha Kumari");
        put("senderName", "Ravi Kumar"); put("contactName", "Sunita Devi"); put("accountHolderName", "Gaya Didi Kitchen SHG");
        put("contactPerson", "Sunita Devi"); put("district", "Gaya"); put("timeZone", "Asia/Kolkata");
        put("actor", "system"); put("legalName", "Bihari Bazaar Exports LLP"); put("supplierName", "Gaya Didi Kitchen SHG"); put("bankName", "State Bank of India");
        put("branch", "Gaya Main Branch"); put("email", "asha@example.com"); put("phone", "+14155550123"); put("contactPhone", "+919876543210");
        put("supportWhatsapp", "+919876543210"); put("recipient", "asha@example.com");
        // Addresses
        put("line1", "350 5th Ave"); put("line2", "Apt 4B"); put("addressLine1", "350 5th Ave"); put("addressLine2", "Apt 4B");
        put("city", "New York"); put("state", "NY"); put("region", "NY"); put("zip", "10001"); put("postalCode", "10001");
        put("countryCode", "US"); put("location", "Jamaica, NY"); put("verificationNotes", "Standardised abbreviations");
        put("providerApiUrl", "https://us-street.api.smarty.com"); put("provider", "Smarty");
        // Shipping
        put("carrier", "DHL Express"); put("returnCarrier", "USPS"); put("minBusinessDays", 7); put("maxBusinessDays", 12);
        put("trackingUrl", "https://www.dhl.com/us-en/home/tracking.html?tracking-id=1234567890");
        // Notes and reasons
        put("note", "Customer asked for delivery after 5 pm"); put("notes", "Customer asked for delivery after 5 pm");
        put("staffNote", "Checked photos, packet was crushed"); put("resolutionNote", "Refunded the damaged item");
        put("reason", "Arrived damaged"); put("cancelReason", "Ordered by mistake"); put("rejectionReason", "Photo does not show the product");
        put("failureReason", "Mailbox full"); put("lastError", "SMTP 452: mailbox full"); put("disabledReason", "Reported lost by the customer");
        // Money-ish integers and counters
        put("quantity", 2); put("qtyOrdered", 100); put("qtyReceived", 60); put("qtyRemaining", 40); put("required", 2); put("picked", 2);
        put("maxQuantity", 10); put("remaining", 37L); put("ordered", 63L); put("attempts", 1); put("units", 180L);
        put("orders", 24L); put("placed", 30L); put("paid", 24L); put("newCustomers", 11L); put("customerCount", 128L);
        put("lowStock", 3L); put("nearExpiry", 2L); put("nearExpiryDays", 30); put("pendingIssueReports", 1L);
        put("pointsBalance", 1250L); put("amount", 250L); put("balanceAfter", 1250L); put("pointsRedeemed", 500L);
        put("pointsToEarn", 120L); put("maxRedeemablePoints", 800L); put("minRedeemPoints", 500); put("maxRedeemPercent", 20);
        put("refereeRewardPoints", 200); put("referrerRewardPoints", 300); put("expireAfterInactiveDays", 365);
        put("usageLimitPerUser", 1); put("usageLimitTotal", 500); put("validityDays", 365); put("windowDays", 30);
        put("intervalDays", 30); put("joinedWithinDays", 30); put("orderedWithinDays", 90); put("notOrderedForDays", 60);
        put("maxOrders", 5); put("ordersAllocated", 4); put("boxesPrepared", 12); put("itemsAdded", 3); put("itemsMissing", 0);
        put("row", 2); put("totalRows", 25); put("rowsWithErrors", 1); put("productsCreated", 8); put("productsUpdated", 4);
        put("variantsCreated", 14); put("variantsUpdated", 6);
        // Dates
        put("shipsOn", "2027-01-10"); put("expectedDate", "2027-01-05"); put("dueOn", "2027-01-24"); put("expiryDate", "2027-02-20");
        put("arrivesFrom", "2027-01-04"); put("arrivesBy", "2027-01-09"); put("effectiveDate", "2026-12-24");
        put("from", "2026-12-01"); put("to", "2026-12-24"); put("fssaiValidUntil", "2027-03-30"); put("couponValidUntil", "2027-01-31");

        ARRAY_ITEMS.put("tags", "festive"); ARRAY_ITEMS.put("allergens", "Wheat"); ARRAY_ITEMS.put("notes", "Standardised abbreviations");
        ARRAY_ITEMS.put("colours", "Maroon"); ARRAY_ITEMS.put("sizes", "M"); ARRAY_ITEMS.put("fabrics", "Silk");
        ARRAY_ITEMS.put("warnings", "Price estimated from similar products"); ARRAY_ITEMS.put("messages", "Row 2: SKU already in use");
        ARRAY_ITEMS.put("columns", "Order number"); ARRAY_ITEMS.put("errors", "price: must be greater than 0");
        ARRAY_ITEMS.put("providers", "Smarty"); ARRAY_ITEMS.put("breadcrumbs", "Sweets & Snacks");
        ARRAY_ITEMS.put("presetAmounts", new BigDecimal("25.00")); ARRAY_ITEMS.put("roles", "CUSTOMER");
    }

    private static void put(String name, Object example) {
        BY_NAME.put(name, example);
    }

    @Override
    public void customise(OpenAPI openApi) {
        Components components = openApi.getComponents();
        if (components == null) {
            components = new Components();
            openApi.setComponents(components);
        }
        if (components.getSchemas() != null) {
            components.getSchemas().values().forEach(schema -> dropEmptyDefaults(schema, 0));
            components.getSchemas().forEach((schemaName, schema) -> fillSchema(schemaName, schema, 0));
        }
        components.addSchemas(PROBLEM_SCHEMA, problemSchema());
        if (openApi.getPaths() != null) {
            openApi.getPaths().values().forEach(this::fixResponses);
        }
    }

    // ---------------------------------------------------------------- defaults

    /**
     * The swagger-core version in use writes {@code "default": null} on every object and {@code "default": ""}
     * on every field. Swagger UI prefers a default over an example, so the sample body showed just
     * {@code null}. Those empty defaults carry no information; drop them.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static void dropEmptyDefaults(Schema schema, int depth) {
        if (schema == null || depth > 6) {
            return;
        }
        if (isEmpty(schema.getDefault())) {
            schema.setDefault(null);
            schema.setDefaultSetFlag(false);
        }
        Map<String, Object> raw = schema.getJsonSchema();
        if (raw != null && raw.containsKey("default") && isEmpty(raw.get("default"))) {
            raw.remove("default");
        }
        if (schema.getProperties() != null) {
            ((Map<String, Schema>) schema.getProperties()).values().forEach(p -> dropEmptyDefaults(p, depth + 1));
        }
        dropEmptyDefaults(schema.getItems(), depth + 1);
        // Spring's Pageable "sort" parameter arrives with empty "contains"/"unevaluatedItems" stubs.
        if (isBlankStub(schema.getContains())) {
            schema.setContains(null);
        }
        if (isBlankStub(schema.getUnevaluatedItems())) {
            schema.setUnevaluatedItems(null);
        }
        if (schema.getAdditionalProperties() instanceof Schema additional) {
            dropEmptyDefaults(additional, depth + 1);
        }
        for (List<Schema> parts : new List[] {schema.getAllOf(), schema.getOneOf(), schema.getAnyOf()}) {
            if (parts != null) {
                parts.forEach(p -> dropEmptyDefaults(p, depth + 1));
            }
        }
    }

    private static boolean isBlankStub(Schema<?> stub) {
        return stub != null && isEmpty(stub.getDefault()) && stub.getType() == null
                && (stub.getTypes() == null || stub.getTypes().isEmpty()) && stub.get$ref() == null;
    }

    /** Null, "", or a Jackson missing/null/"" node (how the annotation's unset default arrives). */
    private static boolean isEmpty(Object value) {
        if (value instanceof JsonNode node) {
            return node.isMissingNode() || node.isNull() || (node.isTextual() && node.asText().isEmpty());
        }
        return value == null || "".equals(value);
    }

    // ---------------------------------------------------------------- examples

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void fillSchema(String owner, Schema<?> schema, int depth) {
        if (schema == null || schema.getProperties() == null || depth > 4) {
            return;
        }
        Map<String, Schema> properties = (Map) schema.getProperties();
        properties.forEach((property, propertySchema) -> fillProperty(owner, property, propertySchema, depth));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void fillProperty(String owner, String property, Schema propertySchema, int depth) {
        if (propertySchema == null || propertySchema.get$ref() != null || propertySchema.getAllOf() != null
                || propertySchema.getOneOf() != null || propertySchema.getAnyOf() != null) {
            return;
        }
        if (propertySchema.getProperties() != null) {
            fillSchema(owner, propertySchema, depth + 1);
            return;
        }
        if (propertySchema.getExample() != null || propertySchema.getEnum() != null) {
            return;
        }
        if ("array".equals(type(propertySchema))) {
            Schema items = propertySchema.getItems();
            if (items != null && items.get$ref() == null && items.getExample() == null && items.getEnum() == null) {
                if (items.getProperties() != null) {
                    fillSchema(owner, items, depth + 1);
                } else {
                    Object example = arrayItemExample(owner, property, items);
                    if (example != null) {
                        items.setExample(example);
                    }
                }
            }
            return;
        }
        Object example = exampleFor(owner, property, propertySchema);
        if (example != null) {
            propertySchema.setExample(example);
        }
    }

    private Object arrayItemExample(String owner, String property, Schema<?> items) {
        Object known = ARRAY_ITEMS.get(property);
        if (known != null) {
            return compatible(known, items);
        }
        if (property.endsWith("Ids")) {
            return idFor(property.substring(0, property.length() - 3) + "Id");
        }
        if (property.endsWith("s") && property.length() > 1) {
            return exampleFor(owner, property.substring(0, property.length() - 1), items);
        }
        return exampleFor(owner, property, items);
    }

    /** A sample value for one property, or null to leave Swagger's default. */
    Object exampleFor(String owner, String property, Schema<?> schema) {
        String type = type(schema);
        String format = schema.getFormat();
        String lower = property.toLowerCase(Locale.ROOT);

        if ("boolean".equals(type)) {
            return !FALSE_BOOLEANS.contains(property);
        }
        if ("date-time".equals(format)) {
            return dateTimeFor(lower);
        }
        if ("date".equals(format)) {
            Object known = BY_NAME.get(property);
            return known instanceof String ? known : "2026-12-24";
        }
        if ("binary".equals(format) || "byte".equals(format)) {
            return null;
        }
        if ("string".equals(type) && "name".equals(property)) {
            return nameFor(owner);
        }
        if ("string".equals(type) && "size".equals(property)) {
            return "M";
        }
        String o = owner == null ? "" : owner.toLowerCase(Locale.ROOT);
        if ((o.contains("supplier") || o.contains("warehouse") || o.contains("company")) && INDIA.containsKey(property)) {
            return compatible(INDIA.get(property), schema);
        }
        Object known = BY_NAME.get(property);
        if (known != null) {
            return compatible(known, schema);
        }
        return switch (type == null ? "" : type) {
            case "string" -> stringFor(owner, property, lower, format);
            case "integer" -> integerFor(lower, format);
            case "number" -> numberFor(lower);
            default -> null;
        };
    }

    private static Object dateTimeFor(String lower) {
        if (lower.startsWith("expires") || lower.startsWith("ends") || lower.startsWith("validto")
                || lower.contains("until") || lower.startsWith("next") || lower.equals("deadline")
                || lower.startsWith("pointsexpire") || lower.startsWith("locked")) {
            return LATER;
        }
        if (lower.startsWith("created") || lower.startsWith("starts") || lower.startsWith("validfrom")
                || lower.startsWith("placed") || lower.startsWith("asked") || lower.startsWith("submitted")
                || lower.startsWith("joined") || lower.startsWith("emailverified")) {
            return EARLIER;
        }
        return NOW;
    }

    private static Object stringFor(String owner, String property, String lower, String format) {
        if ("email".equals(format) || lower.endsWith("email")) {
            return lower.contains("support") ? "support@biharibazaar.com" : "asha@example.com";
        }
        if ("uri".equals(format) || lower.endsWith("url")) {
            if (lower.contains("approve")) {
                return "https://www.sandbox.paypal.com/checkoutnow?token=5O190127TN364715T";
            }
            if (lower.contains("upload")) {
                return "https://storage.example.com/uploads/1f0c2d1e.webp?X-Amz-Signature=...";
            }
            return "https://cdn.example.com/images/2026/12/gaya-thekua.webp";
        }
        if ("uuid".equals(format) || lower.equals("id") || lower.endsWith("id")) {
            return idFor(property);
        }
        if (lower.endsWith("slug")) {
            return owner != null && owner.toLowerCase(Locale.ROOT).contains("subscription") ? "monthly-thekua-box" : "gaya-thekua";
        }
        if (lower.endsWith("by") || lower.endsWith("byuserid")) {
            return "admin@biharibazaar.com";
        }
        if (lower.endsWith("name")) {
            return nameFor(owner);
        }
        if (lower.endsWith("phone") || lower.endsWith("whatsapp")) {
            return "+14155550123";
        }
        if (lower.endsWith("note") || lower.endsWith("notes")) {
            return "Customer asked for delivery after 5 pm";
        }
        if (lower.endsWith("reason")) {
            return "Arrived damaged";
        }
        if (lower.endsWith("number") || lower.endsWith("no")) {
            return "ORD-2026-000123";
        }
        if (lower.endsWith("code")) {
            return "WELCOME10";
        }
        if (lower.endsWith("description") || lower.endsWith("text")) {
            return "Handmade in Gaya by a women's self-help group";
        }
        if (lower.endsWith("title")) {
            return "Chhath Puja specials";
        }
        return null;
    }

    private static Object integerFor(String lower, String format) {
        Number value;
        if (lower.endsWith("days")) {
            value = 30;
        } else if (lower.endsWith("percent")) {
            value = 10;
        } else if (lower.endsWith("g")) {
            value = 500;
        } else if (lower.endsWith("mm")) {
            value = 200;
        } else if (lower.contains("points")) {
            value = 250;
        } else if (lower.startsWith("qty") || lower.contains("quantity") || lower.endsWith("count")) {
            value = 12;
        } else {
            value = 1;
        }
        return "int64".equals(format) ? (Object) value.longValue() : (Object) value.intValue();
    }

    private static Object numberFor(String lower) {
        if (lower.contains("percent")) {
            return new BigDecimal("10");
        }
        if (lower.contains("rate")) {
            return new BigDecimal("84.25");
        }
        if (lower.contains("weight") || lower.endsWith("kg")) {
            return new BigDecimal("1.5");
        }
        return new BigDecimal("24.99");
    }

    private static String nameFor(String owner) {
        String o = owner == null ? "" : owner.toLowerCase(Locale.ROOT);
        if (o.contains("category")) return "Sweets & Snacks";
        if (o.contains("collection")) return "Chhath Puja specials";
        if (o.contains("warehouse")) return "Gaya Main";
        if (o.contains("supplier")) return "Gaya Didi Kitchen SHG";
        if (o.contains("segment")) return "Repeat buyers in New Jersey";
        if (o.contains("plan") || o.contains("subscription")) return "Monthly Thekua Box";
        if (o.contains("combo")) return "Chhath Puja Combo";
        if (o.contains("sale")) return "Chhath Flash Sale";
        if (o.contains("zone")) return "East Coast";
        if (o.contains("box")) return "Box M";
        if (o.contains("coupon")) return "Welcome 10% off";
        if (o.contains("banner")) return "Chhath Special";
        if (o.contains("user") || o.contains("customer") || o.contains("profile") || o.contains("register")
                || o.contains("address") || o.contains("recipient")) return "Asha Kumari";
        if (o.contains("variant")) return "500 g pack";
        return "Gaya Thekua";
    }

    /** A stable, real-looking UUID per property name, so the same field shows the same id everywhere. */
    private static String idFor(String property) {
        return UUID.nameUUIDFromBytes(("biharibazaar:" + property).getBytes(StandardCharsets.UTF_8)).toString();
    }

    /** Keeps a dictionary value only if it suits the property's type (a "size" can be an int or a string). */
    private static Object compatible(Object value, Schema<?> schema) {
        String type = type(schema);
        if (type == null) {
            return value;
        }
        return switch (type) {
            case "string" -> value instanceof String ? value : null;
            case "integer" -> value instanceof Number n
                    ? ("int64".equals(schema.getFormat()) ? (Object) n.longValue() : (Object) n.intValue()) : null;
            case "number" -> value instanceof Number n ? new BigDecimal(n.toString()) : null;
            case "boolean" -> value instanceof Boolean ? value : null;
            default -> null;
        };
    }

    private static String type(Schema<?> schema) {
        if (schema.getType() != null) {
            return schema.getType();
        }
        Set<String> types = schema.getTypes();
        return types == null || types.isEmpty() ? null : types.iterator().next();
    }

    // ---------------------------------------------------------------- responses

    private void fixResponses(PathItem pathItem) {
        pathItem.readOperations().forEach(this::fixResponses);
    }

    private void fixResponses(Operation operation) {
        if (operation.getParameters() != null) {
            operation.getParameters().forEach(parameter -> dropEmptyDefaults(parameter.getSchema(), 0));
        }
        if (operation.getRequestBody() != null && operation.getRequestBody().getContent() != null) {
            operation.getRequestBody().getContent().values().forEach(media -> dropEmptyDefaults(media.getSchema(), 0));
        }
        if (operation.getResponses() != null) {
            operation.getResponses().values().stream()
                    .filter(response -> response.getContent() != null)
                    .forEach(response -> response.getContent().values()
                            .forEach(media -> dropEmptyDefaults(media.getSchema(), 0)));
        }
        ApiResponses responses = operation.getResponses();
        if (responses == null) {
            return;
        }
        boolean hasSuccess = responses.keySet().stream().anyMatch(code -> code.startsWith("2"));
        if (!hasSuccess) {
            // Springdoc put the real return type on the error responses; give it back to a 200.
            Content success = responses.values().stream()
                    .map(ApiResponse::getContent)
                    .filter(content -> content != null && !content.isEmpty())
                    .findFirst()
                    .orElse(null);
            ApiResponse ok = new ApiResponse().description("OK");
            if (success != null) {
                ok.setContent(copy(success));
            }
            responses.put("200", ok);
        }
        new ArrayList<>(responses.entrySet()).forEach(entry -> {
            String code = entry.getKey();
            if (code.startsWith("4") || code.startsWith("5")) {
                ApiResponse response = entry.getValue();
                response.setContent(new Content().addMediaType(PROBLEM_MEDIA_TYPE, new MediaType()
                        .schema(new Schema<>().$ref("#/components/schemas/" + PROBLEM_SCHEMA))
                        .example(problemExample(code, response.getDescription()))));
            }
        });
    }

    private static Content copy(Content content) {
        Content copy = new Content();
        content.forEach((type, media) -> copy.addMediaType(type, new MediaType().schema(media.getSchema())));
        return copy;
    }

    Map<String, Object> problemExample(String code, String description) {
        ErrorCode errorCode = errorCodeFor(code, description);
        Map<String, Object> example = new LinkedHashMap<>();
        example.put("type", "urn:problem-type:" + errorCode.slug());
        example.put("title", errorCode.getTitle());
        example.put("status", errorCode.getStatus().value());
        example.put("detail", detailFor(errorCode, description));
        example.put("instance", "/api/v1/...");
        example.put("errorCode", errorCode.name());
        example.put("timestamp", NOW);
        example.put("traceId", "4bf92f3577b34da6a3ce929d0e0e4736");
        if (errorCode == ErrorCode.VALIDATION_FAILED) {
            example.put("fieldErrors", List.of(Map.of(
                    "field", "email", "message", "must be a well-formed email address", "code", "Email")));
        }
        return example;
    }

    private static ErrorCode errorCodeFor(String code, String description) {
        if (description != null) {
            for (String word : description.split("[^A-Z0-9_]+")) {
                if (ERROR_CODE_TEXT.matcher(word).matches()) {
                    try {
                        return ErrorCode.valueOf(word);
                    } catch (IllegalArgumentException ignored) {
                        // not an error code, keep looking
                    }
                }
            }
        }
        int status;
        try {
            status = Integer.parseInt(code);
        } catch (NumberFormatException e) {
            return ErrorCode.INTERNAL_ERROR;
        }
        return switch (status) {
            case 400 -> ErrorCode.VALIDATION_FAILED;
            case 401 -> ErrorCode.AUTHENTICATION_REQUIRED;
            case 403 -> ErrorCode.ACCESS_DENIED;
            case 404 -> ErrorCode.RESOURCE_NOT_FOUND;
            case 405 -> ErrorCode.METHOD_NOT_ALLOWED;
            case 409 -> ErrorCode.CONFLICT;
            case 413 -> ErrorCode.PAYLOAD_TOO_LARGE;
            case 415 -> ErrorCode.UNSUPPORTED_MEDIA_TYPE;
            case 422 -> ErrorCode.BUSINESS_RULE_VIOLATION;
            case 423 -> ErrorCode.ACCOUNT_LOCKED;
            case 429 -> ErrorCode.TOO_MANY_REQUESTS;
            case 502 -> ErrorCode.PAYMENT_REJECTED;
            case 503 -> ErrorCode.SERVICE_UNAVAILABLE;
            default -> status >= 500 ? ErrorCode.INTERNAL_ERROR : ErrorCode.MALFORMED_REQUEST;
        };
    }

    private static String detailFor(ErrorCode errorCode, String description) {
        if (errorCode == ErrorCode.VALIDATION_FAILED) {
            return "One or more fields are invalid";
        }
        if (errorCode == ErrorCode.RESOURCE_NOT_FOUND) {
            return "Product '0b6f6c1e-2a8d-4f0a-9c4e-5f1f7a2b3c4d' was not found";
        }
        if (description != null && !description.isBlank() && !ERROR_CODE_TEXT.matcher(description.trim()).matches()) {
            return description.trim();
        }
        return errorCode.getTitle();
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static Schema<?> problemSchema() {
        Schema fieldError = new ObjectSchema()
                .addProperty("field", new StringSchema().example("email"))
                .addProperty("message", new StringSchema().example("must be a well-formed email address"))
                .addProperty("code", new StringSchema().example("Email"));
        return new ObjectSchema()
                .description("RFC 7807 problem document. Every error response has this shape.")
                .addProperty("type", new StringSchema().example("urn:problem-type:validation-failed"))
                .addProperty("title", new StringSchema().example("Validation failed"))
                .addProperty("status", new IntegerSchema().example(HttpStatus.BAD_REQUEST.value()))
                .addProperty("detail", new StringSchema().example("One or more fields are invalid"))
                .addProperty("instance", new StringSchema().example("/api/v1/me/addresses"))
                .addProperty("errorCode", new StringSchema().example("VALIDATION_FAILED")
                        .description("Stable machine-readable code; switch on this, not on the text"))
                .addProperty("timestamp", new StringSchema().format("date-time").example(NOW))
                .addProperty("traceId", new StringSchema().example("4bf92f3577b34da6a3ce929d0e0e4736"))
                .addProperty("fieldErrors", new ArraySchema().items(fieldError)
                        .description("Only on VALIDATION_FAILED and other per-field errors"));
    }
}
