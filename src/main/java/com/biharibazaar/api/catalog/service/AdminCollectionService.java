package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.dto.AdminCollectionResponse;
import com.biharibazaar.api.catalog.dto.CollectionProductsRequest;
import com.biharibazaar.api.catalog.dto.CollectionRequest;

import java.util.List;

public interface AdminCollectionService {

    List<AdminCollectionResponse> list();

    AdminCollectionResponse get(String publicId);

    AdminCollectionResponse create(CollectionRequest request);

    AdminCollectionResponse update(String publicId, CollectionRequest request);

    /**
     * Replaces the collection's products with the given list, in that order. Duplicates are removed.
     */
    AdminCollectionResponse replaceProducts(String publicId, CollectionProductsRequest request);

    void delete(String publicId);
}
