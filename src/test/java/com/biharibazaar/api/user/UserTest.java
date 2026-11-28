package com.biharibazaar.api.user;

import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.domain.UserStatus;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class UserTest {

    private static final Instant NOW = Instant.parse("2026-11-28T10:00:00Z");

    @Test
    void registrationNormalisesEmailAndStartsPending() {
        User user = User.registerWithPassword("  Asha@Example.COM ", "Asha", null, "hash", true, NOW);
        assertThat(user.getEmail()).isEqualTo("asha@example.com");
        assertThat(user.getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);
        assertThat(user.getRoles()).containsExactly(Role.CUSTOMER);
        assertThat(user.isMarketingOptIn()).isTrue();
    }

    @Test
    void fifthFailureLocksForConfiguredDurationAndResetsCounter() {
        User user = User.registerWithPassword("a@example.com", "A", null, "hash", false, NOW);
        for (int i = 0; i < 4; i++) {
            assertThat(user.recordFailedLogin(NOW, 5, Duration.ofMinutes(15))).isFalse();
        }
        assertThat(user.recordFailedLogin(NOW, 5, Duration.ofMinutes(15))).isTrue();
        assertThat(user.isLocked(NOW.plusSeconds(899))).isTrue();
        assertThat(user.isLocked(NOW.plusSeconds(900))).isFalse();
        assertThat(user.getFailedLoginAttempts()).isZero();
    }

    @Test
    void successfulLoginClearsLockState() {
        User user = User.registerWithPassword("a@example.com", "A", null, "hash", false, NOW);
        user.recordFailedLogin(NOW, 5, Duration.ofMinutes(15));
        user.recordSuccessfulLogin(NOW);
        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.getLastLoginAt()).isEqualTo(NOW);
    }

    @Test
    void anonymiseRemovesPersonalData() {
        User user = User.registerWithPassword("a@example.com", "Asha", "+14155550123", "hash", true, NOW);
        user.anonymise(NOW);
        assertThat(user.getEmail()).isEqualTo("deleted-" + user.getPublicId() + "@deleted.invalid");
        assertThat(user.getFullName()).isEqualTo(User.DELETED_NAME);
        assertThat(user.getPhone()).isNull();
        assertThat(user.hasPassword()).isFalse();
        assertThat(user.isMarketingOptIn()).isFalse();
        assertThat(user.getStatus()).isEqualTo(UserStatus.DELETED);
        assertThat(user.getDeletedAt()).isEqualTo(NOW);
    }

    @Test
    void unblockRestoresPendingWhenEmailNeverVerified() {
        User pending = User.registerWithPassword("p@example.com", "P", null, "hash", false, NOW);
        pending.block("test");
        pending.unblock();
        assertThat(pending.getStatus()).isEqualTo(UserStatus.PENDING_VERIFICATION);

        User verified = User.registerWithPassword("v@example.com", "V", null, "hash", false, NOW);
        verified.markEmailVerified(NOW);
        verified.block("test");
        verified.unblock();
        assertThat(verified.getStatus()).isEqualTo(UserStatus.ACTIVE);
    }
}
