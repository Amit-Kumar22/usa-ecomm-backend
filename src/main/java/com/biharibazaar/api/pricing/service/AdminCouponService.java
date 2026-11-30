package com.biharibazaar.api.pricing.service;

import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.pricing.dto.CouponRequest;
import com.biharibazaar.api.pricing.dto.CouponResponse;
import org.springframework.data.domain.Pageable;

public interface AdminCouponService {

    PageResponse<CouponResponse> search(String query, Boolean active, Pageable pageable);

    CouponResponse get(String couponPublicId);

    CouponResponse create(CouponRequest request);

    CouponResponse update(String couponPublicId, CouponRequest request);

    void delete(String couponPublicId);
}
