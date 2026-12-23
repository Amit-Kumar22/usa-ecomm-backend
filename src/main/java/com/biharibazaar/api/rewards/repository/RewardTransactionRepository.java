package com.biharibazaar.api.rewards.repository;

import com.biharibazaar.api.rewards.domain.RewardKind;
import com.biharibazaar.api.rewards.domain.RewardReason;
import com.biharibazaar.api.rewards.domain.RewardTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface RewardTransactionRepository extends JpaRepository<RewardTransaction, Long> {

    boolean existsByDedupKey(String dedupKey);

    List<RewardTransaction> findByOrderIdAndReasonIn(Long orderId, Collection<RewardReason> reasons);

    Page<RewardTransaction> findByUserIdOrderByIdDesc(Long userId, Pageable pageable);

    Page<RewardTransaction> findByUserIdAndKindOrderByIdDesc(Long userId, RewardKind kind, Pageable pageable);

    @Query("select coalesce(sum(t.amount), 0) from RewardTransaction t where t.orderId = :orderId and t.reason = :reason")
    long sumByOrderAndReason(@Param("orderId") Long orderId, @Param("reason") RewardReason reason);
}
