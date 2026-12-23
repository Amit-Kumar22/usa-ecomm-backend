package com.biharibazaar.api.rewards.service;

import com.biharibazaar.api.rewards.domain.RewardKind;
import com.biharibazaar.api.rewards.domain.RewardReason;
import com.biharibazaar.api.rewards.domain.RewardWallet;
import com.biharibazaar.api.rewards.domain.RewardsSettings;
import com.biharibazaar.api.rewards.repository.RewardWalletRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Lets points lapse after the configured days without activity.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RewardsJobs {

    private final RewardsSettingsProvider settingsProvider;
    private final RewardWalletRepository wallets;
    private final WalletService walletService;
    private final TransactionTemplate transactions;
    private final Clock clock;

    @Scheduled(cron = "${app.rewards.expire-cron:0 30 4 * * *}", zone = "UTC")
    @SchedulerLock(name = "rewards.expirePoints", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void expirePoints() {
        expireInactive(Instant.now(clock));
    }

    public int expireInactive(Instant now) {
        RewardsSettings s = settingsProvider.current();
        if (s.getExpireAfterInactiveDays() == null) {
            return 0;
        }
        Instant before = now.minus(Duration.ofDays(s.getExpireAfterInactiveDays()));
        int expired = 0;
        for (Long userId : wallets.findInactiveWithPoints(before)) {
            Boolean done = transactions.execute(status -> {
                RewardWallet wallet = walletService.lock(userId);
                if (wallet.getPointsBalance() <= 0 || !wallet.getLastActivityAt().isBefore(before)) {
                    return false;
                }
                return walletService.post(userId, RewardKind.POINTS, RewardReason.EXPIRED, -wallet.getPointsBalance(),
                        null, "EXPIRE:" + userId + ":" + wallet.getLastActivityAt().toEpochMilli(),
                        "No activity for " + s.getExpireAfterInactiveDays() + " days", null).isPresent();
            });
            expired += Boolean.TRUE.equals(done) ? 1 : 0;
        }
        if (expired > 0) {
            log.info("Points expired for {} inactive customer(s)", expired);
        }
        return expired;
    }
}
