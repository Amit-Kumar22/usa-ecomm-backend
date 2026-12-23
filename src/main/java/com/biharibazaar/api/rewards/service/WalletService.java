package com.biharibazaar.api.rewards.service;

import com.biharibazaar.api.rewards.domain.RewardKind;
import com.biharibazaar.api.rewards.domain.RewardReason;
import com.biharibazaar.api.rewards.domain.RewardTransaction;
import com.biharibazaar.api.rewards.domain.RewardWallet;
import com.biharibazaar.api.rewards.repository.RewardTransactionRepository;
import com.biharibazaar.api.rewards.repository.RewardWalletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

/**
 * The only way balances change. Callers run inside a transaction; the wallet row is locked first.
 */
@Service
@RequiredArgsConstructor
public class WalletService {

    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RewardWalletRepository wallets;
    private final RewardTransactionRepository transactions;
    private final JdbcTemplate jdbc;
    private final Clock clock;

    /** The wallet, created when missing. Not locked. */
    @Transactional(propagation = Propagation.MANDATORY)
    public RewardWallet wallet(Long userId) {
        return wallets.findById(userId).orElseGet(() -> {
            create(userId);
            return wallets.findById(userId).orElseThrow();
        });
    }

    /** The wallet, created when missing, locked until the transaction ends. */
    @Transactional(propagation = Propagation.MANDATORY)
    public RewardWallet lock(Long userId) {
        Optional<RewardWallet> wallet = wallets.findForUpdate(userId);
        if (wallet.isPresent()) {
            return wallet.get();
        }
        create(userId);
        return wallets.findForUpdate(userId).orElseThrow();
    }

    /**
     * Changes a balance once per {@code dedupKey}. Returns empty when that key was already used.
     * A negative amount must not take the balance below zero.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<RewardTransaction> post(Long userId, RewardKind kind, RewardReason reason, long amount, Long orderId,
                                            String dedupKey, String note, String actor) {
        RewardWallet wallet = lock(userId);
        if (amount == 0 || (dedupKey != null && transactions.existsByDedupKey(dedupKey))) {
            return Optional.empty();
        }
        return Optional.of(transactions.save(RewardTransaction.post(wallet, kind, reason, amount, orderId, dedupKey,
                note, actor, Instant.now(clock))));
    }

    private void create(Long userId) {
        Timestamp now = Timestamp.from(Instant.now(clock));
        for (int attempt = 0; attempt < 5; attempt++) {
            int inserted = jdbc.update("""
                    INSERT IGNORE INTO reward_wallets (user_id, referral_code, last_activity_at, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?)""", userId, code(), now, now, now);
            if (inserted == 1 || wallets.existsById(userId)) {
                return;
            }
            // The code was taken; try another one.
        }
        throw new IllegalStateException("Could not create a rewards wallet for user " + userId);
    }

    private static String code() {
        StringBuilder code = new StringBuilder(8);
        for (int i = 0; i < 8; i++) {
            code.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
        }
        return code.toString();
    }
}
