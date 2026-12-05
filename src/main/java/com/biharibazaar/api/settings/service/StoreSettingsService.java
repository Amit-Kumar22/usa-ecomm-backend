package com.biharibazaar.api.settings.service;

import com.biharibazaar.api.settings.dto.StoreInfoResponse;
import com.biharibazaar.api.settings.dto.StoreSettingsRequest;
import com.biharibazaar.api.settings.dto.StoreSettingsResponse;

public interface StoreSettingsService {

    StoreSettingsResponse get();

    /**
     * Applies to new checkouts at once; orders already placed keep their terms.
     */
    StoreSettingsResponse update(StoreSettingsRequest request);

    StoreInfoResponse publicInfo();
}
