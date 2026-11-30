package com.biharibazaar.api.shipping;

import com.biharibazaar.api.shipping.config.ShippingProperties;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import com.biharibazaar.api.shipping.service.Parcel;
import com.biharibazaar.api.shipping.service.ParcelCalculator;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ParcelCalculatorTest {

    private final ParcelCalculator calculator = new ParcelCalculator(new ShippingProperties(250, 5000, Map.of(
            ServiceLevel.STANDARD, new ShippingProperties.DeliveryEstimate(7, 12),
            ServiceLevel.EXPRESS, new ShippingProperties.DeliveryEstimate(3, 5))));

    @Test
    void chargesTheLargerOfActualAndVolumetricWeight() {
        // 20 x 10 x 10 cm / 5000 = 0.4 kg each
        Parcel light = calculator.pack(List.of(new ParcelCalculator.Item(3, 100, 200, 100, 100)));
        assertThat(light).isEqualTo(new Parcel(300, 250, 1200));
        assertThat(light.packageWeightG()).isEqualTo(550);
        assertThat(light.chargeableWeightG()).isEqualTo(1200);

        Parcel dense = calculator.pack(List.of(new ParcelCalculator.Item(3, 900, 200, 100, 100)));
        assertThat(dense.chargeableWeightG()).isEqualTo(2950);
    }

    @Test
    void roundsVolumeUpOnceAndUsesWeightWhenDimensionsAreMissing() {
        assertThat(calculator.pack(List.of(new ParcelCalculator.Item(1, 10, 1, 1, 1),
                new ParcelCalculator.Item(1, 10, 1, 1, 1))).volumetricWeightG()).isEqualTo(1);
        assertThat(calculator.pack(List.of(new ParcelCalculator.Item(2, 560, null, 100, 100))).volumetricWeightG())
                .isEqualTo(1120);
    }

    @Test
    void hugeOrdersDoNotOverflow() {
        Parcel parcel = calculator.pack(List.of(new ParcelCalculator.Item(4950, 1_000_000, 2000, 2000, 2000)));
        assertThat(parcel.packageWeightG()).isEqualTo(Integer.MAX_VALUE);
        assertThat(parcel.volumetricWeightG()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void everyServiceLevelNeedsADeliveryEstimate() {
        assertThatThrownBy(() -> new ShippingProperties(250, 5000,
                Map.of(ServiceLevel.STANDARD, new ShippingProperties.DeliveryEstimate(7, 12))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
