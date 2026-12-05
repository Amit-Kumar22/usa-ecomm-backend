package com.biharibazaar.api.cms.repository;

import com.biharibazaar.api.cms.domain.StaticPage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StaticPageRepository extends JpaRepository<StaticPage, Long> {

    Optional<StaticPage> findBySlug(String slug);

    List<StaticPage> findByPublishedTrue();
}
