package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.dto.AdminBannerResponse;
import com.biharibazaar.api.catalog.dto.BannerRequest;

import java.util.List;

public interface AdminBannerService {

    List<AdminBannerResponse> list();

    AdminBannerResponse get(String publicId);

    AdminBannerResponse create(BannerRequest request);

    AdminBannerResponse update(String publicId, BannerRequest request);

    void delete(String publicId);
}
