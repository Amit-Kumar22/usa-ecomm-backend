package com.biharibazaar.api.procurement.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.procurement.dto.BankDetailsResponse;
import com.biharibazaar.api.procurement.dto.SupplierRequest;
import com.biharibazaar.api.procurement.dto.SupplierResponse;
import org.springframework.data.domain.Pageable;

public interface SupplierService {

    PageResponse<SupplierResponse> search(String q, Boolean active, Pageable pageable);

    SupplierResponse get(String supplierId);

    SupplierResponse create(SupplierRequest request);

    /**
     * Replaces the supplier's details. Omitting bankDetails keeps the stored bank details.
     */
    SupplierResponse update(String supplierId, SupplierRequest request);

    void delete(String supplierId);

    /**
     * Unmasked bank details for paying the supplier (SUPER_ADMIN only; access is logged).
     */
    BankDetailsResponse revealBankDetails(String supplierId);
}
