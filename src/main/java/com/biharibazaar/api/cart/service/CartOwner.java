package com.biharibazaar.api.cart.service;

/**
 * Who a cart request is for: the signed-in user, otherwise the guest token (which may be absent).
 */
public record CartOwner(String userPublicId, String guestToken) {

    public boolean isUser() {
        return userPublicId != null;
    }

    @Override
    public String toString() {
        return isUser() ? "CartOwner[user=" + userPublicId + "]" : "CartOwner[guest]";
    }
}
