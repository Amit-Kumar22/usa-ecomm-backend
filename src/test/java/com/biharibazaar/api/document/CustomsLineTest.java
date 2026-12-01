package com.biharibazaar.api.document;

import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.document.service.CustomsLine;
import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderItem;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CustomsLineTest {

    @Test
    void lineValuesAlwaysAddUpToWhatWasPaid() {
        for (int quantity = 1; quantity <= 10; quantity++) {
            for (long net = quantity; net < 200; net++) {
                List<CustomsLine> lines = lines(quantity, net, quantity);
                assertThat(total(lines)).isEqualTo(net);
                assertThat(lines.stream().mapToInt(CustomsLine::quantity).sum()).isEqualTo(quantity);
                assertThat(lines).hasSizeBetween(1, 2).allMatch(line -> line.quantity() > 0);
            }
        }
    }

    @Test
    void aPartOfTheUnitsHasItsShareOfTheValue() {
        assertThat(lines(3, 1000, 1)).singleElement().satisfies(line ->
                assertThat(line.unitValue().amountMinor()).isEqualTo(334));
        assertThat(total(lines(3, 1000, 2))).isEqualTo(667);
    }

    @Test
    void freeGoodsAreDeclaredAtTheirSellingPrice() {
        assertThat(total(lines(2, 0, 2))).isEqualTo(2598);
    }

    private static long total(List<CustomsLine> lines) {
        return lines.stream().mapToLong(line -> line.total().amountMinor()).sum();
    }

    private static List<CustomsLine> lines(int ordered, long netMinor, int inParcel) {
        CustomerOrder order = mock(CustomerOrder.class);
        when(order.money(anyLong())).thenAnswer(call -> Money.ofMinor(call.getArgument(0), "USD"));
        OrderItem item = mock(OrderItem.class);
        when(item.getQuantity()).thenReturn(ordered);
        when(item.getNetAmountMinor()).thenReturn(netMinor);
        when(item.getUnitPriceMinor()).thenReturn(1299L);
        return CustomsLine.of(order, item, inParcel);
    }
}
