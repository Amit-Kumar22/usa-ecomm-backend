package com.biharibazaar.api.catalog.service;

import com.biharibazaar.api.catalog.domain.Banner;
import com.biharibazaar.api.catalog.dto.AdminBannerResponse;
import com.biharibazaar.api.catalog.dto.BannerRequest;
import com.biharibazaar.api.catalog.mapper.CatalogMapper;
import com.biharibazaar.api.catalog.repository.BannerRepository;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.text.SlugGenerator;
import com.biharibazaar.api.security.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@PreAuthorize(Role.HAS_ADMIN)
public class AdminBannerServiceImpl implements AdminBannerService {

    private final BannerRepository bannerRepository;
    private final com.biharibazaar.api.media.service.MediaService mediaService;
    private final CatalogMapper mapper;
    private final CatalogCacheInvalidator cacheInvalidator;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public List<AdminBannerResponse> list() {
        Instant now = Instant.now(clock);
        return bannerRepository.findByDeletedAtIsNullOrderByPlacementAscSortOrderAsc().stream()
                .map(banner -> mapper.adminBanner(banner, now)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AdminBannerResponse get(String publicId) {
        return mapper.adminBanner(require(publicId), Instant.now(clock));
    }

    @Override
    @Transactional
    public AdminBannerResponse create(BannerRequest request) {
        Banner banner = bannerRepository.save(new Banner(details(request)));
        cacheInvalidator.invalidateAfterCommit();
        return mapper.adminBanner(banner, Instant.now(clock));
    }

    @Override
    @Transactional
    public AdminBannerResponse update(String publicId, BannerRequest request) {
        Banner banner = require(publicId);
        banner.update(details(request));
        cacheInvalidator.invalidateAfterCommit();
        return mapper.adminBanner(banner, Instant.now(clock));
    }

    @Override
    @Transactional
    public void delete(String publicId) {
        require(publicId).softDelete(Instant.now(clock));
        cacheInvalidator.invalidateAfterCommit();
    }

    /**
     * Link targets: slugs for PRODUCT/CATEGORY/COLLECTION, an absolute https URL for URL, nothing for NONE.
     */
    private Banner.BannerDetails details(BannerRequest request) {
        List<FieldErrorItem> errors = new ArrayList<>();
        String target = CatalogRules.blankToNull(request.linkTarget());
        switch (request.linkType()) {
            case NONE -> target = null;
            case URL -> {
                if (target == null || !isHttpsUrl(target)) {
                    errors.add(new FieldErrorItem("linkTarget", "must be an absolute https URL", "Url"));
                }
            }
            default -> {
                if (target == null || !SlugGenerator.isValid(target)) {
                    errors.add(new FieldErrorItem("linkTarget", "must be the slug of the linked item", "Slug"));
                }
            }
        }
        if (request.startsAt() != null && request.endsAt() != null && !request.endsAt().isAfter(request.startsAt())) {
            errors.add(new FieldErrorItem("endsAt", "must be after startsAt", "Window"));
        }
        CatalogRules.throwIfAny(errors);
        return new Banner.BannerDetails(request.title().strip(), CatalogRules.blankToNull(request.subtitle()),
                mediaService.requireReady(request.imageAssetId()), request.placement(), request.linkType(), target,
                request.sortOrder() == null ? 0 : request.sortOrder(), request.startsAt(), request.endsAt(),
                request.active() == null || request.active());
    }

    private static boolean isHttpsUrl(String value) {
        try {
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private Banner require(String publicId) {
        return bannerRepository.findByPublicIdAndDeletedAtIsNull(publicId)
                .orElseThrow(() -> NotFoundException.of("Banner", publicId));
    }
}
