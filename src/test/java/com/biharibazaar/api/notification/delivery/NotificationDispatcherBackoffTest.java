package com.biharibazaar.api.notification.delivery;

import com.biharibazaar.api.notification.NotificationTestProperties;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class NotificationDispatcherBackoffTest {

    private final NotificationDispatcher dispatcher = new NotificationDispatcher(null, null,
            NotificationTestProperties.create(null), List.of(), new SyncTaskExecutor(),
            mock(PlatformTransactionManager.class), Clock.systemUTC());

    @Test
    void waitDoublesAfterEachFailureUpToTheMaximum() {
        assertThat(dispatcher.backoff(1)).isEqualTo(Duration.ofSeconds(30));
        assertThat(dispatcher.backoff(2)).isEqualTo(Duration.ofMinutes(1));
        assertThat(dispatcher.backoff(3)).isEqualTo(Duration.ofMinutes(2));
        assertThat(dispatcher.backoff(5)).isEqualTo(Duration.ofMinutes(8));
        assertThat(dispatcher.backoff(8)).isEqualTo(Duration.ofHours(1));
        assertThat(dispatcher.backoff(40)).isEqualTo(Duration.ofHours(1));
    }
}
