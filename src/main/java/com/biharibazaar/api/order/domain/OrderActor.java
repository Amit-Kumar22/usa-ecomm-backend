package com.biharibazaar.api.order.domain;

import java.util.Objects;

/**
 * Who changed an order.
 *
 * @param id the user's publicId; null for SYSTEM and PAYMENT
 */
public record OrderActor(Type type, String id) {

    public static final OrderActor SYSTEM = new OrderActor(Type.SYSTEM, null);
    /** A verified answer from the payment provider. */
    public static final OrderActor PAYMENT = new OrderActor(Type.PAYMENT, null);

    public static OrderActor customer(String userPublicId) {
        return new OrderActor(Type.CUSTOMER, Objects.requireNonNull(userPublicId));
    }

    public static OrderActor staff(String userPublicId) {
        return new OrderActor(Type.STAFF, Objects.requireNonNull(userPublicId));
    }

    public enum Type {
        CUSTOMER,
        STAFF,
        SYSTEM,
        PAYMENT
    }
}
