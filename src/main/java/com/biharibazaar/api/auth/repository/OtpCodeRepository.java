package com.biharibazaar.api.auth.repository;

import com.biharibazaar.api.auth.domain.OtpCode;
import com.biharibazaar.api.auth.domain.OtpPurpose;
import com.biharibazaar.api.user.domain.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OtpCodeRepository extends JpaRepository<OtpCode, Long> {

    Optional<OtpCode> findFirstByUserAndPurposeOrderByCreatedAtDesc(User user, OtpPurpose purpose);

    List<OtpCode> findByUserAndPurposeAndCreatedAtAfterOrderByCreatedAtAsc(User user, OtpPurpose purpose,
                                                                         Instant since);

    List<OtpCode> findByUserAndPurposeAndConsumedAtIsNullAndSupersededAtIsNull(User user, OtpPurpose purpose);

    @Modifying(flushAutomatically = true)
    @Query("delete from OtpCode o where o.user = :user")
    int deleteAllForUser(@Param("user") User user);
}
