package com.biharibazaar.api.cms.service;

import com.biharibazaar.api.cms.domain.PageSlug;
import com.biharibazaar.api.cms.domain.StaticPage;
import com.biharibazaar.api.cms.dto.StaticPageRequest;
import com.biharibazaar.api.cms.dto.StaticPageResponse;
import com.biharibazaar.api.cms.dto.StaticPageSummaryResponse;
import com.biharibazaar.api.cms.repository.StaticPageRepository;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.security.Role;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class StaticPageServiceImpl implements StaticPageService {

    private final StaticPageRepository repository;
    private final Clock clock;

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional(readOnly = true)
    public List<StaticPageSummaryResponse> list() {
        Map<String, StaticPage> saved = repository.findAll().stream()
                .collect(Collectors.toMap(StaticPage::getSlug, Function.identity()));
        return Arrays.stream(PageSlug.values()).map(page -> {
            StaticPage found = saved.get(page.slug());
            return found == null ? new StaticPageSummaryResponse(page.slug(), page.defaultTitle(), false, false, null)
                    : summary(found);
        }).toList();
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional(readOnly = true)
    public StaticPageResponse get(String slug) {
        PageSlug page = require(slug);
        return repository.findBySlug(page.slug()).map(StaticPageServiceImpl::view)
                .orElseThrow(() -> NotFoundException.of("Page", slug));
    }

    @Override
    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public StaticPageResponse save(String slug, StaticPageRequest request) {
        PageSlug page = require(slug);
        StaticPage saved = repository.findBySlug(page.slug()).orElseGet(() -> new StaticPage(page));
        saved.update(new StaticPage.Content(request.title().strip(), request.body(), blankToNull(request.seoTitle()),
                blankToNull(request.seoDescription()), request.published()), Instant.now(clock));
        saved = repository.saveAndFlush(saved);
        log.info("Page {} saved (published: {})", page.slug(), saved.isPublished());
        return view(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StaticPageSummaryResponse> listPublished() {
        return repository.findByPublishedTrue().stream()
                .sorted(Comparator.comparing(found -> PageSlug.fromSlug(found.getSlug()).orElseThrow().ordinal()))
                .map(StaticPageServiceImpl::summary).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public StaticPageResponse getPublished(String slug) {
        return repository.findBySlug(slug).filter(StaticPage::isPublished).map(StaticPageServiceImpl::view)
                .orElseThrow(() -> NotFoundException.of("Page", slug));
    }

    private static PageSlug require(String slug) {
        return PageSlug.fromSlug(slug).orElseThrow(() -> NotFoundException.of("Page", slug));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static StaticPageSummaryResponse summary(StaticPage page) {
        return new StaticPageSummaryResponse(page.getSlug(), page.getTitle(), true, page.isPublished(), page.getUpdatedAt());
    }

    private static StaticPageResponse view(StaticPage page) {
        return new StaticPageResponse(page.getSlug(), page.getTitle(), page.getBody(), page.getSeoTitle(),
                page.getSeoDescription(), page.isPublished(), page.getPublishedAt(), page.getUpdatedAt());
    }
}
