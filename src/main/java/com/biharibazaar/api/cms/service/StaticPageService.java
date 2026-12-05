package com.biharibazaar.api.cms.service;

import com.biharibazaar.api.cms.dto.StaticPageRequest;
import com.biharibazaar.api.cms.dto.StaticPageResponse;
import com.biharibazaar.api.cms.dto.StaticPageSummaryResponse;

import java.util.List;

public interface StaticPageService {

    /**
     * Every page the storefront can link to, written or not.
     */
    List<StaticPageSummaryResponse> list();

    StaticPageResponse get(String slug);

    StaticPageResponse save(String slug, StaticPageRequest request);

    List<StaticPageSummaryResponse> listPublished();

    StaticPageResponse getPublished(String slug);
}
