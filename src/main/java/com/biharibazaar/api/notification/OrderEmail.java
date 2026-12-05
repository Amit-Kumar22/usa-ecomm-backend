package com.biharibazaar.api.notification;

import java.util.List;

/**
 * What the order confirmation email shows. Amounts are ready to display.
 */
public record OrderEmail(String orderId, String orderNumber, List<Item> items, List<Amount> amounts, String total,
                         List<String> addressLines, String deliveryEstimate) {

    public record Item(String name, int quantity, String total) {
    }

    public record Amount(String label, String value) {
    }
}
