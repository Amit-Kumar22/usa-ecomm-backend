package com.biharibazaar.api.notification.repository;

import com.biharibazaar.api.notification.domain.DeviceToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface DeviceTokenRepository extends JpaRepository<DeviceToken, Long> {

    List<DeviceToken> findByUserIdOrderByLastSeenAtDesc(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DeviceToken d where d.tokenHash = :tokenHash")
    Optional<DeviceToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    /**
     * Creates the row unless a concurrent request already did; the caller then locks and updates it.
     */
    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO device_tokens (public_id, user_id, token, token_hash, platform, app_version, last_seen_at,
                                       created_at, updated_at, created_by, updated_by, version)
            VALUES (:publicId, :userId, :token, :tokenHash, :platform, :appVersion, :now, :now, :now, :actor, :actor, 0)
            ON DUPLICATE KEY UPDATE token_hash = token_hash""")
    void insertIfAbsent(@Param("publicId") String publicId, @Param("userId") Long userId, @Param("token") String token,
                        @Param("tokenHash") String tokenHash, @Param("platform") String platform,
                        @Param("appVersion") String appVersion, @Param("now") java.time.Instant now,
                        @Param("actor") String actor);

    @Modifying
    @Query("delete from DeviceToken d where d.tokenHash = :tokenHash")
    int deleteByTokenHash(@Param("tokenHash") String tokenHash);

    @Modifying
    @Query("delete from DeviceToken d where d.tokenHash = :tokenHash and d.userId = :userId")
    int deleteByTokenHashAndUserId(@Param("tokenHash") String tokenHash, @Param("userId") Long userId);

    @Modifying
    @Query("delete from DeviceToken d where d.userId = :userId")
    int deleteByUserId(@Param("userId") Long userId);
}
