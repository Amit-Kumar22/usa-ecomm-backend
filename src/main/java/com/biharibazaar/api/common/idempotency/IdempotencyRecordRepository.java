package com.biharibazaar.api.common.idempotency;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface IdempotencyRecordRepository extends JpaRepository<IdempotencyRecord, Long> {

    Optional<IdempotencyRecord> findByScopeAndOwnerReferenceAndIdempotencyKey(
            String scope, String ownerReference, String idempotencyKey);

    @Modifying
    @Query("delete from IdempotencyRecord r where r.expiresAt <= :cutoff")
    int deleteExpired(@Param("cutoff") Instant cutoff);
}
