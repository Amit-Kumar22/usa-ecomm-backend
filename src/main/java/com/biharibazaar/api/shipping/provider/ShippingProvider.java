package com.biharibazaar.api.shipping.provider;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.order.domain.ShippingAddress;
import com.biharibazaar.api.shipping.domain.ShipmentStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Books parcels with a courier. {@link ManualShippingProvider} is the only one for now. A courier API can
 * be added as another bean without changing fulfilment. Calls may go over the network, so never make them
 * inside a database transaction.
 */
public interface ShippingProvider {

    /** Saved with each shipment, e.g. {@code MANUAL}. */
    String code();

    BookedShipment createShipment(BookingRequest request);

    /**
     * Cancels a booking before the courier has collected the parcel.
     */
    void cancelShipment(String trackingNumber);

    default List<Rate> getRates(Parcel parcel) {
        throw unsupported("rates");
    }

    /**
     * The parcel's journey so far, with the courier's statuses already mapped to ours.
     */
    default List<TrackingEvent> track(String trackingNumber) {
        throw unsupported("tracking");
    }

    /**
     * @return the courier's pickup confirmation number
     */
    default String schedulePickup(String trackingNumber, Instant readyAt, Instant closesAt) {
        throw unsupported("pickups");
    }

    private BusinessRuleException unsupported(String feature) {
        return new BusinessRuleException("Shipping provider " + code() + " does not support " + feature + ".");
    }

    /**
     * @param carrier        entered by staff for manual bookings, otherwise null; so are the next two
     * @param trackingNumber the courier's air waybill number
     */
    record BookingRequest(Parcel parcel, String carrier, String trackingNumber, String trackingUrl) {
    }

    record Parcel(String orderNumber, ShippingAddress address, int lengthMm, int widthMm, int heightMm, int grossWeightG) {
    }

    /**
     * @param labelPdf the courier's label, or null when staff print it at the counter
     */
    record BookedShipment(String carrier, String trackingNumber, String trackingUrl, byte[] labelPdf) {
    }

    record Rate(String serviceCode, String serviceName, Money price, LocalDate estimatedDelivery) {
    }

    record TrackingEvent(ShipmentStatus status, String description, String location, Instant occurredAt) {
    }
}
