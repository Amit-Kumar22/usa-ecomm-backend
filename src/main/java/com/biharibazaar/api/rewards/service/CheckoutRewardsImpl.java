package com.biharibazaar.api.rewards.service;

import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.order.service.CheckoutRewards;
import com.biharibazaar.api.rewards.domain.RewardKind;
import com.biharibazaar.api.rewards.domain.RewardReason;
import com.biharibazaar.api.rewards.domain.RewardTransaction;
import com.biharibazaar.api.rewards.domain.RewardWallet;
import com.biharibazaar.api.rewards.domain.RewardsSettings;
import com.biharibazaar.api.rewards.repository.RewardTransactionRepository;
import com.biharibazaar.api.rewards.repository.RewardWalletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class CheckoutRewardsImpl implements CheckoutRewards {

    private final RewardsSettingsProvider settingsProvider;
    private final RewardWalletRepository wallets;
    private final RewardTransactionRepository transactions;
    private final WalletService walletService;

    @Override
    @Transactional(readOnly = true)
    public Applied quote(Long userId, Money total, Money goods, Long redeemPoints, boolean useStoreCredit) {
        RewardsSettings s = settingsProvider.current();
        Optional<RewardWallet> wallet = wallets.findById(userId);
        long points = wallet.map(RewardWallet::getPointsBalance).orElse(0L);
        long credit = wallet.map(RewardWallet::getCreditBalanceMinor).orElse(0L);
        String currency = total.currency();
        long room = Math.max(0, total.amountMinor() - MIN_AMOUNT_DUE.amountMinor());

        long maxPoints = 0;
        if (s.isPointsEnabled()) {
            long maxDiscount = Math.min(room, total.amountMinor() * s.getMaxRedeemPercent() / 100);
            maxPoints = Math.min(points, maxDiscount * s.getRedeemPointsPerDollar() / 100);
            if (maxPoints < s.getMinRedeemPoints()) {
                maxPoints = 0;
            }
        }
        long wanted = redeemPoints == null ? 0 : redeemPoints;
        if (wanted > 0) {
            String problem = !s.isPointsEnabled() ? "points cannot be used right now"
                    : wanted > points ? "you have " + points + " points"
                    : wanted < s.getMinRedeemPoints() ? "use at least " + s.getMinRedeemPoints() + " points"
                    : wanted > maxPoints ? "at most " + maxPoints + " points can be used on this order" : null;
            if (problem != null) {
                throw new ValidationException("These points cannot be used.",
                        List.of(new FieldErrorItem("redeemPoints", problem, "Rewards")));
            }
        }
        long pointsDiscount = wanted * 100 / s.getRedeemPointsPerDollar();
        long afterPoints = total.amountMinor() - pointsDiscount;
        long creditUsed = 0;
        if (useStoreCredit && s.isStoreCreditEnabled()) {
            creditUsed = Math.max(0, Math.min(credit, afterPoints - MIN_AMOUNT_DUE.amountMinor()));
        }
        long due = afterPoints - creditUsed;
        long toEarn = s.isPointsEnabled()
                ? Math.max(0, goods.amountMinor() - pointsDiscount) * s.getEarnPointsPerDollar() / 100 : 0;
        Summary summary = new Summary(s.isPointsEnabled(), points, maxPoints, s.getMinRedeemPoints(),
                s.getRedeemPointsPerDollar(), toEarn, s.isStoreCreditEnabled(), Money.ofMinor(credit, currency));
        return new Applied(wanted, Money.ofMinor(pointsDiscount, currency), Money.ofMinor(creditUsed, currency),
                Money.ofMinor(due, currency), summary);
    }

    @Override
    @Transactional
    public void redeem(Long userId, Long orderId, Applied applied) {
        RewardWallet wallet = walletService.lock(userId);
        if (wallet.getPointsBalance() < applied.pointsRedeemed()
                || wallet.getCreditBalanceMinor() < applied.storeCredit().amountMinor()) {
            throw new ConflictException(ErrorCode.CHECKOUT_TOTAL_CHANGED,
                    "Your points or store credit balance has changed. Review the total and confirm again.");
        }
        walletService.post(userId, RewardKind.POINTS, RewardReason.REDEEMED, -applied.pointsRedeemed(), orderId,
                "REDEEM:POINTS:" + orderId, null, null);
        walletService.post(userId, RewardKind.STORE_CREDIT, RewardReason.REDEEMED, -applied.storeCredit().amountMinor(),
                orderId, "REDEEM:CREDIT:" + orderId, null, null);
    }

    @Override
    @Transactional
    public void release(Long orderId) {
        for (RewardTransaction used : transactions.findByOrderIdAndReasonIn(orderId, List.of(RewardReason.REDEEMED))) {
            walletService.post(used.getUserId(), used.getKind(), RewardReason.REDEMPTION_RETURNED, -used.getAmount(),
                    orderId, "RETURN:" + used.getId(), null, null);
        }
    }
}
