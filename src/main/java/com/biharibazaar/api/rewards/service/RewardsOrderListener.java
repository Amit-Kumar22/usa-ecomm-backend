package com.biharibazaar.api.rewards.service;

import com.biharibazaar.api.order.domain.CustomerOrder;
import com.biharibazaar.api.order.domain.OrderPaymentStatus;
import com.biharibazaar.api.order.event.OrderDeliveredEvent;
import com.biharibazaar.api.order.event.OrderRefundedEvent;
import com.biharibazaar.api.order.repository.CustomerOrderRepository;
import com.biharibazaar.api.order.service.CheckoutRewards;
import com.biharibazaar.api.rewards.domain.RewardKind;
import com.biharibazaar.api.rewards.domain.RewardReason;
import com.biharibazaar.api.rewards.domain.RewardWallet;
import com.biharibazaar.api.rewards.domain.RewardsSettings;
import com.biharibazaar.api.rewards.repository.RewardTransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

/**
 * Points are earned when an order is delivered, and taken back in proportion when it is refunded. Events come from
 * the outbox and may repeat, so every change has a dedup key.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RewardsOrderListener {

    private final CustomerOrderRepository orders;
    private final RewardsSettingsProvider settingsProvider;
    private final WalletService walletService;
    private final RewardTransactionRepository transactions;
    private final CheckoutRewards checkoutRewards;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    @EventListener
    public void onDelivered(OrderDeliveredEvent event) {
        CustomerOrder order = orders.findByPublicId(event.orderId()).orElse(null);
        if (order == null) {
            return;
        }
        RewardsSettings s = settingsProvider.current();
        if (s.isPointsEnabled() && order.total().isPositive()) {
            long base = Math.max(0, order.goodsMinor() - order.getPointsDiscountMinor());
            long refunded = refunded(order.getId());
            long paid = order.getTotalMinor();
            if (refunded > 0) {
                base = base * Math.max(0, paid - refunded) / paid;
            }
            long points = base * s.getEarnPointsPerDollar() / 100;
            walletService.post(order.getUserId(), RewardKind.POINTS, RewardReason.EARNED, points, order.getId(),
                    "EARN:" + order.getId(), "Order " + order.getOrderNumber(), null);
        }
        rewardReferral(order, s);
    }

    @EventListener
    public void onRefunded(OrderRefundedEvent event) {
        CustomerOrder order = orders.findByPublicId(event.orderId()).orElse(null);
        if (order == null || order.getTotalMinor() <= 0) {
            return;
        }
        long earned = transactions.sumByOrderAndReason(order.getId(), RewardReason.EARNED);
        long reversed = -transactions.sumByOrderAndReason(order.getId(), RewardReason.EARN_REVERSED);
        if (earned > reversed) {
            long take = Math.min(earned - reversed, earned * event.amountMinor() / order.getTotalMinor());
            RewardWallet wallet = walletService.lock(order.getUserId());
            take = Math.min(take, wallet.getPointsBalance());
            walletService.post(order.getUserId(), RewardKind.POINTS, RewardReason.EARN_REVERSED, -take, order.getId(),
                    "EARN_REVERSED:" + event.refundId(), "Refund on order " + order.getOrderNumber(), null);
        }
        if (order.getPaymentStatus() == OrderPaymentStatus.REFUNDED && settingsProvider.current().isRestoreOnFullRefund()) {
            checkoutRewards.release(order.getId());
        }
    }

    private void rewardReferral(CustomerOrder order, RewardsSettings s) {
        RewardWallet wallet = walletService.lock(order.getUserId());
        if (!s.isReferralEnabled() || wallet.getReferredByUserId() == null || wallet.isReferralRewarded()
                || order.goodsMinor() < s.getReferralMinOrderMinor()) {
            return;
        }
        Instant now = Instant.now(clock);
        wallet.markReferralRewarded(now);
        walletService.post(order.getUserId(), RewardKind.POINTS, RewardReason.REFERRAL_REFEREE, s.getRefereeRewardPoints(),
                order.getId(), "REFERRAL_REFEREE:" + order.getUserId(), "Welcome reward for joining by referral", null);
        walletService.post(wallet.getReferredByUserId(), RewardKind.POINTS, RewardReason.REFERRAL_REFERRER,
                s.getReferrerRewardPoints(), null, "REFERRAL_REFERRER:" + order.getUserId(),
                "Your friend's first order arrived", null);
        log.info("Referral rewarded for user {} (order {})", order.getUserId(), order.getOrderNumber());
    }

    private long refunded(Long orderId) {
        Long sum = jdbc.queryForObject("SELECT COALESCE(SUM(amount_minor), 0) FROM refunds WHERE order_id = ? "
                + "AND status = 'COMPLETED'", Long.class, orderId);
        return sum == null ? 0 : sum;
    }
}
