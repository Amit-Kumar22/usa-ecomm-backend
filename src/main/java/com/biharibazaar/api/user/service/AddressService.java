package com.biharibazaar.api.user.service;

import com.biharibazaar.api.user.dto.AddressRequest;
import com.biharibazaar.api.user.dto.AddressResponse;

import java.util.List;

/**
 * The caller's US address book. Exactly one live address is the default whenever any exist.
 */
public interface AddressService {

    int MAX_ADDRESSES_PER_USER = 20;

    List<AddressResponse> list(String userPublicId);

    AddressResponse get(String userPublicId, String addressPublicId);

    AddressResponse create(String userPublicId, AddressRequest request);

    AddressResponse update(String userPublicId, String addressPublicId, AddressRequest request);

    AddressResponse setDefault(String userPublicId, String addressPublicId);

    void delete(String userPublicId, String addressPublicId);
}
