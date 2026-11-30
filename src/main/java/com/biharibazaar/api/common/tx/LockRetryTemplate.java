package com.biharibazaar.api.common.tx;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Supplier;

/**
 * Runs a unit of work in its own READ COMMITTED transaction, and runs it again from the start after a
 * deadlock, lock timeout or version conflict. The work must not call external services, because it can
 * run more than once.
 */
@Slf4j
@Component
public class LockRetryTemplate {

    private static final int MAX_ATTEMPTS = 4;

    private final TransactionTemplate transactions;

    public LockRetryTemplate(PlatformTransactionManager transactionManager) {
        this.transactions = new TransactionTemplate(transactionManager);
        this.transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    public <T> T execute(Supplier<T> work) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("A retryable unit of work must own its transaction");
        }
        for (int attempt = 1; ; attempt++) {
            try {
                return transactions.execute(status -> work.get());
            } catch (ConcurrencyFailureException ex) {
                if (attempt >= MAX_ATTEMPTS) {
                    throw ex;
                }
                log.warn("Concurrent update (attempt {} of {}): {}", attempt, MAX_ATTEMPTS, ex.getClass().getSimpleName());
            }
        }
    }
}
