package com.biharibazaar.api.document.service;

import com.biharibazaar.api.document.dto.DocumentResponse;

import java.util.List;

public interface OrderDocumentService {

    /**
     * The customer's invoice. It is made the first time it is asked for, and never changes. The caller has
     * checked who may see it.
     */
    PdfFile customerInvoice(Long orderId);

    /**
     * Makes the commercial invoice and packing list of the open, packed parcel. Repeat it after a change;
     * the newest documents count.
     */
    List<DocumentResponse> createShippingDocuments(String orderPublicId);

    List<DocumentResponse> list(String orderPublicId);

    PdfFile download(String documentPublicId);
}
