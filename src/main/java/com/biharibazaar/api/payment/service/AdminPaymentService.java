package com.biharibazaar.api.payment.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.payment.dto.AdminPaymentFilter;
import com.biharibazaar.api.payment.dto.AdminPaymentResponse;
import org.springframework.data.domain.Pageable;

public interface AdminPaymentService {

    PageResponse<AdminPaymentResponse> search(AdminPaymentFilter filter, Pageable pageable);
}
