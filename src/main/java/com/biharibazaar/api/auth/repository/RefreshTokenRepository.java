package com.biharibazaar.api.auth.repository;

import com.biharibazaar.api.auth.domain.RefreshToken;
import com.biharibazaar.api.auth.domain.RevocationReason;
import com.biharibazaar.api.user.domain.User;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    /**
     * Row-locks the token so two concurrent refreshes with the same token cannot both succeed.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from RefreshToken t join fetch t.user where t.tokenHash = :tokenHash")
    Optional<RefreshToken> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    @Modifying(flushAutomatically = true)
    @Query("""
            update RefreshToken t set t.revokedAt = :now, t.revokedReason = :reason, t.updatedAt = :now, t.version = t.version + 1
            where t.familyId = :familyId and t.revokedAt is null""")
    int revokeFamily(@Param("familyId") String familyId, @Param("reason") RevocationReason reason,
                     @Param("now") Instant now);

    @Modifying(flushAutomatically = true)
    @Query("""
            update RefreshToken t set t.revokedAt = :now, t.revokedReason = :reason, t.updatedAt = :now, t.version = t.version + 1
            where t.user = :user and t.revokedAt is null""")
    int revokeAllForUser(@Param("user") User user, @Param("reason") RevocationReason reason,
                         @Param("now") Instant now);
}
