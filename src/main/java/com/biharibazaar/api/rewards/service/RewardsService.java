package com.biharibazaar.api.rewards.service;

import com.biharibazaar.api.catalog.dto.MoneyResponse;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.NotFoundException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.money.Currencies;
import com.biharibazaar.api.common.money.Money;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.rewards.domain.RewardKind;
import com.biharibazaar.api.rewards.domain.RewardReason;
import com.biharibazaar.api.rewards.domain.RewardTransaction;
import com.biharibazaar.api.rewards.domain.RewardWallet;
import com.biharibazaar.api.rewards.domain.RewardsSettings;
import com.biharibazaar.api.rewards.dto.RewardAdjustmentRequest;
import com.biharibazaar.api.rewards.dto.RewardTransactionResponse;
import com.biharibazaar.api.rewards.dto.RewardsResponse;
import com.biharibazaar.api.rewards.dto.RewardsSettingsRequest;
import com.biharibazaar.api.rewards.dto.RewardsSettingsResponse;
import com.biharibazaar.api.rewards.repository.RewardTransactionRepository;
import com.biharibazaar.api.rewards.repository.RewardWalletRepository;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.domain.UserStatus;
import com.biharibazaar.api.user.repository.UserRepository;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class RewardsService {

    private final RewardsSettingsProvider settingsProvider;
    private final WalletService walletService;
    private final RewardWalletRepository wallets;
    private final RewardTransactionRepository transactions;
    private final UserLookup userLookup;
    private final UserRepository userRepository;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    // ---------------------------------------------------------------- customer

    @Transactional
    public RewardsResponse mine(String userPublicId) {
        return view(walletService.wallet(userLookup.requireActiveCaller(userPublicId).getId()));
    }

    @Transactional(readOnly = true)
    public PageResponse<RewardTransactionResponse> myHistory(String userPublicId, RewardKind kind, int page, int size) {
        return history(userLookup.requireActiveCaller(userPublicId).getId(), kind, page, size);
    }

    /** Joins with a friend's code, before the first paid order. */
    @Transactional
    public RewardsResponse useReferralCode(String userPublicId, String code) {
        User user = userLookup.requireActiveCaller(userPublicId);
        RewardsSettings s = settingsProvider.current();
        if (!s.isReferralEnabled()) {
            throw new BusinessRuleException("Referrals are not available right now.");
        }
        RewardWallet wallet = walletService.lock(user.getId());
        if (wallet.getReferredByUserId() != null) {
            throw new ConflictException(ErrorCode.CONFLICT, "You have already used a referral code.");
        }
        Long paid = jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE user_id = ? AND paid_at IS NOT NULL",
                Long.class, user.getId());
        if (paid != null && paid > 0) {
            throw new ConflictException(ErrorCode.CONFLICT, "Referral codes work only before your first order.");
        }
        RewardWallet referrer = wallets.findByReferralCode(code.strip().toUpperCase(Locale.ROOT))
                .filter(found -> !found.getUserId().equals(user.getId()))
                .orElseThrow(() -> new ValidationException("This referral code is not valid.",
                        List.of(new FieldErrorItem("code", "unknown code", "Referral"))));
        wallet.referredBy(referrer.getUserId(), Instant.now(clock));
        return view(wallet);
    }

    // ---------------------------------------------------------------- admin

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional(readOnly = true)
    public RewardsSettingsResponse settings() {
        return settingsView(settingsProvider.current());
    }

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public RewardsSettingsResponse updateSettings(RewardsSettingsRequest r) {
        RewardsSettings s = settingsProvider.current();
        s.update(new RewardsSettings.Values(r.pointsEnabled(), r.earnPointsPerDollar(), r.redeemPointsPerDollar(),
                r.minRedeemPoints(), r.maxRedeemPercent(), r.expireAfterInactiveDays(), r.storeCreditEnabled(),
                r.referralEnabled(), r.referrerRewardPoints(), r.refereeRewardPoints(),
                Money.ofMajor(r.referralMinOrder(), Currencies.SELLING).amountMinor(), r.restoreOnFullRefund()),
                CurrentUser.publicId(), Instant.now(clock));
        log.info("Rewards settings changed by {}", CurrentUser.publicId());
        return settingsView(s);
    }

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional
    public RewardsResponse customer(String userId) {
        return view(walletService.wallet(customerId(userId)));
    }

    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    @Transactional(readOnly = true)
    public PageResponse<RewardTransactionResponse> customerHistory(String userId, RewardKind kind, int page, int size) {
        return history(customerId(userId), kind, page, size);
    }

    @PreAuthorize(Role.HAS_ADMIN)
    @Transactional
    public RewardsResponse adjust(String userId, RewardAdjustmentRequest request) {
        Long id = customerId(userId);
        long amount;
        if (request.kind() == RewardKind.POINTS) {
            if (request.amount().stripTrailingZeros().scale() > 0) {
                throw new ValidationException("Points are whole numbers.",
                        List.of(new FieldErrorItem("amount", "must be a whole number of points", "Rewards")));
            }
            amount = request.amount().longValueExact();
        } else {
            amount = request.amount().movePointRight(2).setScale(0, java.math.RoundingMode.UNNECESSARY).longValueExact();
        }
        if (amount == 0) {
            throw new ValidationException("The amount cannot be zero.",
                    List.of(new FieldErrorItem("amount", "cannot be zero", "Rewards")));
        }
        RewardWallet wallet = walletService.lock(id);
        if (wallet.balance(request.kind()) + amount < 0) {
            throw new BusinessRuleException("The customer has only " + wallet.balance(request.kind())
                    + (request.kind() == RewardKind.POINTS ? " points." : " cents of store credit."));
        }
        walletService.post(id, request.kind(), RewardReason.ADMIN_ADJUSTMENT, amount, null, null,
                request.note().strip(), CurrentUser.publicId());
        log.info("Rewards of user {} adjusted by {}: {} {}", userId, CurrentUser.publicId(), amount, request.kind());
        return view(wallet);
    }

    // ---------------------------------------------------------------- helpers

    private Long customerId(String userPublicId) {
        return userRepository.findByPublicId(userPublicId).filter(u -> u.getStatus() != UserStatus.DELETED)
                .map(User::getId).orElseThrow(() -> NotFoundException.of("User", userPublicId));
    }

    private PageResponse<RewardTransactionResponse> history(Long userId, RewardKind kind, int page, int size) {
        Page<RewardTransaction> found = kind == null
                ? transactions.findByUserIdOrderByIdDesc(userId, PageRequest.of(page, size))
                : transactions.findByUserIdAndKindOrderByIdDesc(userId, kind, PageRequest.of(page, size));
        List<Long> orderIds = found.getContent().stream().map(RewardTransaction::getOrderId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        Map<Long, String> numbers = orderIds.isEmpty() ? Map.of() : jdbc.queryForList(
                        "SELECT id, order_number FROM orders WHERE id IN (" + String.join(",",
                                orderIds.stream().map(x -> "?").toList()) + ")", orderIds.toArray()).stream()
                .collect(Collectors.toMap(row -> ((Number) row.get("id")).longValue(),
                        row -> (String) row.get("order_number")));
        return PageResponse.of(found, t -> new RewardTransactionResponse(t.getPublicId(), t.getKind(), t.getReason(),
                t.getAmount(), t.getKind() == RewardKind.STORE_CREDIT ? money(t.getAmount()) : null, t.getBalanceAfter(),
                t.getOrderId() == null ? null : numbers.get(t.getOrderId()), t.getNote(), t.getCreatedAt()));
    }

    private RewardsResponse view(RewardWallet wallet) {
        RewardsSettings s = settingsProvider.current();
        Instant expireAt = s.getExpireAfterInactiveDays() == null || wallet.getPointsBalance() == 0 ? null
                : wallet.getLastActivityAt().plus(Duration.ofDays(s.getExpireAfterInactiveDays()));
        return new RewardsResponse(s.isPointsEnabled(), wallet.getPointsBalance(),
                money(wallet.getPointsBalance() * 100 / s.getRedeemPointsPerDollar()), s.getEarnPointsPerDollar(),
                s.getRedeemPointsPerDollar(), s.getMinRedeemPoints(), s.getMaxRedeemPercent(),
                s.getExpireAfterInactiveDays(), expireAt, s.isStoreCreditEnabled(),
                money(wallet.getCreditBalanceMinor()),
                new RewardsResponse.Referral(s.isReferralEnabled(), wallet.getReferralCode(), s.getReferrerRewardPoints(),
                        s.getRefereeRewardPoints(), money(s.getReferralMinOrderMinor()),
                        wallet.getReferredByUserId() != null,
                        wallets.countByReferredByUserIdAndReferralRewardedTrue(wallet.getUserId())));
    }

    private static RewardsSettingsResponse settingsView(RewardsSettings s) {
        return new RewardsSettingsResponse(s.isPointsEnabled(), s.getEarnPointsPerDollar(), s.getRedeemPointsPerDollar(),
                s.getMinRedeemPoints(), s.getMaxRedeemPercent(), s.getExpireAfterInactiveDays(), s.isStoreCreditEnabled(),
                s.isReferralEnabled(), s.getReferrerRewardPoints(), s.getRefereeRewardPoints(),
                money(s.getReferralMinOrderMinor()), s.isRestoreOnFullRefund(), s.getUpdatedAt(), s.getUpdatedBy());
    }

    private static MoneyResponse money(long minor) {
        return MoneyResponse.of(Money.ofMinor(minor, Currencies.SELLING));
    }

}
