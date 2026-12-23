package com.biharibazaar.api.order.service;

import com.biharibazaar.api.catalog.domain.ProductVariant;
import com.biharibazaar.api.catalog.repository.ProductVariantRepository;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.order.dto.DeliveryEstimateResponse;
import com.biharibazaar.api.order.dto.DeliveryQuoteResponse;
import com.biharibazaar.api.settings.service.StoreSettingsProvider;
import com.biharibazaar.api.shipping.service.Parcel;
import com.biharibazaar.api.shipping.service.ParcelCalculator;
import com.biharibazaar.api.shipping.service.ShippingQuote;
import com.biharibazaar.api.shipping.service.ShippingQuoteRequest;
import com.biharibazaar.api.shipping.service.ShippingRateProvider;
import com.biharibazaar.api.user.domain.UsState;
import com.biharibazaar.api.user.service.UsStateDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * "Delivery to NJ: $35.50, arrives Jan 5 – Jan 12" on the product page.
 */
@Service
@RequiredArgsConstructor
public class DeliveryQuoteService {

    static final ZoneId US_EASTERN = ZoneId.of("America/New_York");

    private final ProductVariantRepository variants;
    private final UsStateDirectory states;
    private final ParcelCalculator parcelCalculator;
    private final ShippingRateProvider shippingRateProvider;
    private final StoreSettingsProvider storeSettings;
    private final Clock clock;

    @Transactional(readOnly = true)
    public DeliveryQuoteResponse quote(String variantId, int quantity, String stateCode, String zip) {
        ProductVariant variant = variants.findLiveByPublicId(variantId)
                .filter(found -> found.getProduct().isVisibleOnStorefront())
                .orElseThrow(() -> NotFoundException.of("Variant", variantId));
        String state = stateCode.strip().toUpperCase(Locale.ROOT);
        var settings = storeSettings.current();
        MoneyResponse threshold = settings.freeShippingThreshold() == null ? null
                : MoneyResponse.of(settings.freeShippingThreshold());
        if (states.find(state).filter(UsState::isShippable).isEmpty()) {
            return new DeliveryQuoteResponse(state, threshold, List.of());
        }
        Parcel parcel = parcelCalculator.pack(List.of(new ParcelCalculator.Item(quantity, variant.getShippingWeightG(),
                variant.getLengthMm(), variant.getWidthMm(), variant.getHeightMm())));
        LocalDate today = LocalDate.now(clock.withZone(US_EASTERN));
        List<DeliveryQuoteResponse.Option> options = shippingRateProvider.quotes(new ShippingQuoteRequest(state, zip, parcel,
                        variant.getPrice().times(quantity))).stream()
                .sorted(Comparator.comparing((ShippingQuote quote) -> quote.price().amountMinor()))
                .map(quote -> {
                    int min = quote.estimate().minBusinessDays();
                    int max = quote.estimate().maxBusinessDays();
                    return new DeliveryQuoteResponse.Option(quote.serviceLevel(), MoneyResponse.of(quote.price()), min, max,
                            DeliveryEstimateResponse.of(min, max).label(), addBusinessDays(today, min),
                            addBusinessDays(today, max));
                }).toList();
        return new DeliveryQuoteResponse(state, threshold, options);
    }

    static LocalDate addBusinessDays(LocalDate from, int days) {
        LocalDate date = from;
        int added = 0;
        while (added < days) {
            date = date.plusDays(1);
            if (date.getDayOfWeek() != DayOfWeek.SATURDAY && date.getDayOfWeek() != DayOfWeek.SUNDAY) {
                added++;
            }
        }
        return date;
    }
}
