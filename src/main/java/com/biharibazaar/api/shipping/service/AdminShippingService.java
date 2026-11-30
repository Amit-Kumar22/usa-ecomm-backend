package com.biharibazaar.api.shipping.service;

import com.biharibazaar.api.shipping.domain.ServiceLevel;
import com.biharibazaar.api.shipping.dto.ShippingSlabsRequest;
import com.biharibazaar.api.shipping.dto.ShippingZoneRequest;
import com.biharibazaar.api.shipping.dto.ShippingZoneResponse;

import java.util.List;

public interface AdminShippingService {

    List<ShippingZoneResponse> list();

    ShippingZoneResponse get(String zonePublicId);

    ShippingZoneResponse create(ShippingZoneRequest request);

    ShippingZoneResponse update(String zonePublicId, ShippingZoneRequest request);

    ShippingZoneResponse replaceSlabs(String zonePublicId, ServiceLevel level, ShippingSlabsRequest request);

    void delete(String zonePublicId);
}
