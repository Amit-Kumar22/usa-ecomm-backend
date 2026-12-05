package com.biharibazaar.api.notification.repository;

import com.biharibazaar.api.notification.domain.Notification;
import com.biharibazaar.api.notification.domain.NotificationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long>, JpaSpecificationExecutor<Notification> {

    boolean existsByDedupKey(String dedupKey);

    Optional<Notification> findByPublicId(String publicId);

    /**
     * Pending rows that are due, and claims that have expired.
     */
    @Query("select n.id from Notification n where n.status in :statuses and n.nextAttemptAt <= :now order by n.nextAttemptAt, n.id")
    List<Long> findDueIds(@Param("statuses") Collection<NotificationStatus> statuses, @Param("now") Instant now,
                          Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select n from Notification n where n.id = :id")
    Optional<Notification> findByIdForUpdate(@Param("id") Long id);

    @Modifying
    @Query(nativeQuery = true, value = "DELETE FROM notifications WHERE created_at < :cutoff LIMIT :batch")
    int deleteOlderThan(@Param("cutoff") Instant cutoff, @Param("batch") int batch);
}
