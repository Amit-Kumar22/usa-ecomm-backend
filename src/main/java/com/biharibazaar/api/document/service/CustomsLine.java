package com.biharibazaar.api.document.service;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderItem;

import java.util.ArrayList;
import java.util.List;

/**
 * Goods as declared to customs: units that share one value. Discounts often do not divide evenly, so one
 * order item can become two lines whose unit values differ by a cent. The total is then always exact.
 */
public record CustomsLine(OrderItem item, int quantity, Money unitValue) {

    public Money total() {
        return unitValue.times(quantity);
    }

    /**
     * @param quantity how many of the item's units are in the parcel
     */
    public static List<CustomsLine> of(CustomerOrder order, OrderItem item, int quantity) {
        // Customs needs a real value, even for goods that a coupon made free.
        long total = item.getNetAmountMinor() > 0 ? item.getNetAmountMinor()
                : Math.multiplyExact(item.getUnitPriceMinor(), (long) item.getQuantity());
        long unit = total / item.getQuantity();
        int withExtraCent = (int) Math.min(quantity, total % item.getQuantity());
        List<CustomsLine> lines = new ArrayList<>();
        if (withExtraCent > 0) {
            lines.add(new CustomsLine(item, withExtraCent, order.money(unit + 1)));
        }
        if (quantity > withExtraCent) {
            lines.add(new CustomsLine(item, quantity - withExtraCent, order.money(unit)));
        }
        return lines;
    }
}
