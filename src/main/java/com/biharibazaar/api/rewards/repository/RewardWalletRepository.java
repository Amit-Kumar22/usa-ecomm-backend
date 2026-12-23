package com.biharibazaar.api.rewards.repository;

import com.biharibazaar.api.rewards.domain.RewardWallet;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface RewardWalletRepository extends JpaRepository<RewardWallet, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from RewardWallet w where w.userId = :userId")
    Optional<RewardWallet> findForUpdate(@Param("userId") Long userId);

    Optional<RewardWallet> findByReferralCode(String referralCode);

    long countByReferredByUserIdAndReferralRewardedTrue(Long userId);

    @Query("select w.userId from RewardWallet w where w.pointsBalance > 0 and w.lastActivityAt < :before order by w.userId")
    List<Long> findInactiveWithPoints(@Param("before") Instant before);
}
