package com.biharibazaar.api.shipping.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.shipping.domain.ServiceLevel;
import com.biharibazaar.api.shipping.domain.ShippingRate;
import com.biharibazaar.api.shipping.domain.ShippingZone;
import com.biharibazaar.api.shipping.dto.ShippingSlabsRequest;
import com.biharibazaar.api.shipping.dto.ShippingZoneRequest;
import com.biharibazaar.api.shipping.dto.ShippingZoneResponse;
import com.biharibazaar.api.shipping.repository.ShippingRateRepository;
import com.biharibazaar.api.shipping.repository.ShippingZoneRepository;
import com.biharibazaar.api.user.domain.UsState;
import com.biharibazaar.api.user.service.UsStateDirectory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

@Slf4j
@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN)
public class AdminShippingServiceImpl implements AdminShippingService {

    private final ShippingZoneRepository zoneRepository;
    private final ShippingRateRepository rateRepository;
    private final UsStateDirectory stateDirectory;

    @Override
    @Transactional(readOnly = true)
    public List<ShippingZoneResponse> list() {
        return zoneRepository.findAllByOrderByCodeAsc().stream().map(this::response).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ShippingZoneResponse get(String zonePublicId) {
        return response(require(zonePublicId));
    }

    @Override
    @Transactional
    public ShippingZoneResponse create(ShippingZoneRequest request) {
        if (zoneRepository.existsByCode(request.code())) {
            throw new ConflictException(ErrorCode.SHIPPING_ZONE_CONFLICT, "Zone " + request.code() + " already exists.");
        }
        ShippingZone zone = new ShippingZone(request.code());
        apply(zone, request);
        return response(zoneRepository.saveAndFlush(zone));
    }

    @Override
    @Transactional
    public ShippingZoneResponse update(String zonePublicId, ShippingZoneRequest request) {
        ShippingZone zone = require(zonePublicId);
        if (!zone.getCode().equals(request.code())) {
            throw ValidationException.ofField("code", "cannot be changed", "Immutable");
        }
        apply(zone, request);
        return response(zoneRepository.saveAndFlush(zone));
    }

    @Override
    @Transactional
    public ShippingZoneResponse replaceSlabs(String zonePublicId, ServiceLevel level, ShippingSlabsRequest request) {
        Set<Integer> weights = new HashSet<>();
        for (int i = 0; i < request.slabs().size(); i++) {
            if (!weights.add(request.slabs().get(i).upToWeightG())) {
                throw ValidationException.ofField("slabs[" + i + "].upToWeightG", "appears more than once", "Unique");
            }
        }
        // Locked so that two admins replacing the same slabs cannot mix their results.
        ShippingZone zone = zoneRepository.findByPublicIdForUpdate(zonePublicId)
                .orElseThrow(() -> NotFoundException.of("Shipping zone", zonePublicId));
        rateRepository.deleteSlabs(zone, level);
        rateRepository.saveAllAndFlush(request.slabs().stream()
                .map(slab -> new ShippingRate(zone, level, slab.upToWeightG(),
                        Money.ofMajor(slab.price(), Currencies.SELLING)))
                .toList());
        log.info("Replaced the {} rates of shipping zone {} with {} slab(s)", level, zone.getCode(), request.slabs().size());
        return response(zone);
    }

    @Override
    @Transactional
    public void delete(String zonePublicId) {
        ShippingZone zone = zoneRepository.findByPublicIdForUpdate(zonePublicId)
                .orElseThrow(() -> NotFoundException.of("Shipping zone", zonePublicId));
        if (rateRepository.existsByZone(zone)) {
            throw new ConflictException(ErrorCode.SHIPPING_ZONE_CONFLICT,
                    "Zone " + zone.getCode() + " still has rates. Remove them first, or deactivate the zone.");
        }
        zoneRepository.delete(zone);
    }

    private void apply(ShippingZone zone, ShippingZoneRequest request) {
        Set<String> states = new TreeSet<>();
        for (String state : request.states()) {
            String code = state.toUpperCase(Locale.ROOT);
            if (stateDirectory.find(code).filter(UsState::isShippable).isEmpty()) {
                throw ValidationException.ofField("states", code + " is not a state we ship to", "ShippableState");
            }
            states.add(code);
        }
        if (!states.isEmpty()) {
            zoneRepository.findByAnyState(states).stream().filter(other -> !other.equals(zone)).findFirst()
                    .ifPresent(other -> {
                        Set<String> shared = new TreeSet<>(other.getStates());
                        shared.retainAll(states);
                        throw new ConflictException(ErrorCode.SHIPPING_ZONE_CONFLICT,
                                String.join(", ", shared) + " already in zone " + other.getCode() + ".");
                    });
        }
        zone.update(request.name().strip(), request.active() == null || request.active(), states);
    }

    private ShippingZone require(String publicId) {
        return zoneRepository.findByPublicId(publicId).orElseThrow(() -> NotFoundException.of("Shipping zone", publicId));
    }

    private ShippingZoneResponse response(ShippingZone zone) {
        return new ShippingZoneResponse(zone.getPublicId(), zone.getCode(), zone.getName(),
                zone.getStates().stream().sorted().toList(), zone.isActive(),
                rateRepository.findByZoneOrderByServiceLevelAscUpToWeightGAsc(zone).stream()
                        .map(rate -> new ShippingZoneResponse.Rate(rate.getServiceLevel(), rate.getUpToWeightG(),
                                MoneyResponse.of(rate.getPrice())))
                        .toList());
    }
}
