package com.biharibazaar.api.shipping.provider;

import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.ValidationException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * For parcels booked at the courier's counter or website: staff enter the tracking number and record
 * tracking updates themselves.
 */
@Component
public class ManualShippingProvider implements ShippingProvider {

    public static final String CODE = "MANUAL";

    @Override
    public String code() {
        return CODE;
    }

    @Override
    public BookedShipment createShipment(BookingRequest request) {
        List<FieldErrorItem> errors = new ArrayList<>();
        if (request.carrier() == null || request.carrier().isBlank()) {
            errors.add(new FieldErrorItem("carrier", "is required for MANUAL bookings", "Required"));
        }
        if (request.trackingNumber() == null || request.trackingNumber().isBlank()) {
            errors.add(new FieldErrorItem("trackingNumber", "is required for MANUAL bookings", "Required"));
        }
        if (!errors.isEmpty()) {
            throw new ValidationException("The booking is not complete.", errors);
        }
        return new BookedShipment(request.carrier().strip(), request.trackingNumber().strip().toUpperCase(Locale.ROOT),
                request.trackingUrl() == null || request.trackingUrl().isBlank() ? null : request.trackingUrl().strip(), null);
    }

    /**
     * Staff cancel the booking with the courier themselves.
     */
    @Override
    public void cancelShipment(String trackingNumber) {
        // Nothing to call.
    }
}
