package com.biharibazaar.api.report.domain;

import java.util.Arrays;
import java.util.Optional;

public enum ReportType {
    SALES("sales", "Sales", "One row per order paid in the period, with every price component and refunds", true),
    PRODUCT_SALES("product-sales", "Product sales", "Units and revenue per SKU from orders paid in the period", true),
    INVENTORY_VALUATION("inventory-valuation", "Inventory valuation",
            "Stock on hand now at purchase cost (INR), per warehouse and SKU. Ignores the period.", false),
    GROSS_MARGIN("gross-margin", "Gross margin",
            "Goods revenue (USD) against the purchase cost (INR) of the batches allocated, converted with the "
                    + "admin exchange rate on the payment day. Fully refunded orders are left out.", true),
    COUPON_USAGE("coupon-usage", "Coupon usage", "Redemptions per coupon on orders paid in the period", true),
    SHIPPING_COST("shipping-cost", "Shipping cost vs charged",
            "Per parcel handed over in the period: what the customer paid for shipping against the courier bill", true),
    REFUNDS("refunds", "Refunds", "Refunds requested in the period, with their PayPal status", true),
    GST_EXPORT("gst-export", "GST export register",
            "Per shipped line for the CA: commercial invoice, HS code, quantity and value in USD and INR. "
                    + "Exports under LUT, so IGST is zero.", true);

    private final String slug;
    private final String title;
    private final String description;
    private final boolean usesPeriod;

    ReportType(String slug, String title, String description, boolean usesPeriod) {
        this.slug = slug;
        this.title = title;
        this.description = description;
        this.usesPeriod = usesPeriod;
    }

    public String slug() {
        return slug;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public boolean usesPeriod() {
        return usesPeriod;
    }

    public static Optional<ReportType> fromSlug(String value) {
        return Arrays.stream(values()).filter(type -> type.slug.equals(value)).findFirst();
    }
}
