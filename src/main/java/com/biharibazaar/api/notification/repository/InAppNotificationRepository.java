package com.biharibazaar.api.notification.repository;

import com.biharibazaar.api.notification.domain.InAppNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface InAppNotificationRepository extends JpaRepository<InAppNotification, Long> {

    boolean existsByDedupKey(String dedupKey);

    Page<InAppNotification> findByUserIdOrderByIdDesc(Long userId, Pageable pageable);

    Page<InAppNotification> findByUserIdAndReadAtIsNullOrderByIdDesc(Long userId, Pageable pageable);

    long countByUserIdAndReadAtIsNull(Long userId);

    Optional<InAppNotification> findByPublicIdAndUserId(String publicId, Long userId);

    @Modifying
    @Query("update InAppNotification n set n.readAt = :now, n.updatedAt = :now, n.version = n.version + 1 "
            + "where n.userId = :userId and n.readAt is null")
    int markAllRead(@Param("userId") Long userId, @Param("now") Instant now);

    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM in_app_notifications WHERE created_at < :cutoff LIMIT :batch")
    int deleteOlderThan(@Param("cutoff") Instant cutoff, @Param("batch") int batch);
}
