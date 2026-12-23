package com.biharibazaar.api.user.domain;

import com.biharibazaar.api.audit.AuditTrail;
import com.biharibazaar.api.common.domain.BaseEntity;
import com.biharibazaar.api.security.Role;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

/**
 * A customer or staff account. Email is the login identifier and is always stored lower-cased.
 */
@Getter
@AuditTrail
@Entity
@Table(name = "users")
public class User extends BaseEntity {

    public static final String DELETED_EMAIL_DOMAIN = "deleted.invalid";
    public static final String DELETED_NAME = "Deleted user";

    @Column(name = "email", nullable = false, length = 254)
    private String email;

    @Column(name = "phone", length = 16)
    private String phone;

    @Column(name = "password_hash", length = 100)
    private String passwordHash;

    @Column(name = "full_name", nullable = false, length = 120)
    private String fullName;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 32)
    private UserStatus status;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "marketing_opt_in", nullable = false)
    private boolean marketingOptIn;

    @Column(name = "marketing_consent_updated_at")
    private Instant marketingConsentUpdatedAt;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "password_changed_at")
    private Instant passwordChangedAt;

    @Column(name = "google_subject", length = 255)
    private String googleSubject;

    @Column(name = "blocked_reason", length = 500)
    private String blockedReason;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "role_code", nullable = false, length = 32)
    private Set<Role> roles = new HashSet<>();

    protected User() {
        // Required by JPA.
    }

    private User(String email, String fullName, String phone, UserStatus status, Set<Role> roles) {
        this.email = normalizeEmail(email);
        this.fullName = Objects.requireNonNull(fullName).strip();
        this.phone = phone;
        this.status = status;
        this.roles.addAll(roles);
    }

    /**
     * Self-registration with email and password; the account stays pending until the email OTP is confirmed.
     */
    public static User registerWithPassword(String email, String fullName, String phone, String passwordHash,
                                            boolean marketingOptIn, Instant now) {
        User user = new User(email, fullName, phone, UserStatus.PENDING_VERIFICATION, EnumSet.of(Role.CUSTOMER));
        user.passwordHash = Objects.requireNonNull(passwordHash);
        user.passwordChangedAt = now;
        user.updateMarketingConsent(marketingOptIn, now);
        return user;
    }

    /**
     * Quick (guest) checkout: an account with no password, created when someone asks for an email sign-in
     * code. It stays pending until the code is confirmed. A password can be added later through
     * forgot-password or change-password.
     */
    public static User registerPasswordless(String email, String fullName, boolean marketingOptIn, Instant now) {
        User user = new User(email, fullName, null, UserStatus.PENDING_VERIFICATION, EnumSet.of(Role.CUSTOMER));
        user.updateMarketingConsent(marketingOptIn, now);
        return user;
    }

    /**
     * Sign-up through Google; Google has already verified the email.
     */
    public static User registerWithGoogle(String email, String fullName, String googleSubject, Instant now) {
        User user = new User(email, fullName, null, UserStatus.ACTIVE, EnumSet.of(Role.CUSTOMER));
        user.googleSubject = Objects.requireNonNull(googleSubject);
        user.emailVerifiedAt = now;
        return user;
    }

    /**
     * Staff account created by a SUPER_ADMIN. It has no password until the invitee sets one.
     */
    public static User createStaff(String email, String fullName, String phone, Set<Role> roles) {
        return new User(email, fullName, phone, UserStatus.ACTIVE, roles);
    }

    public static User bootstrapSuperAdmin(String email, String fullName, String passwordHash, Instant now) {
        User user = new User(email, fullName, null, UserStatus.ACTIVE, EnumSet.of(Role.SUPER_ADMIN));
        user.passwordHash = Objects.requireNonNull(passwordHash);
        user.passwordChangedAt = now;
        user.emailVerifiedAt = now;
        return user;
    }

    public static String normalizeEmail(String email) {
        return Objects.requireNonNull(email, "email must not be null").strip().toLowerCase(java.util.Locale.ROOT);
    }

    public Set<Role> getRoles() {
        return Collections.unmodifiableSet(roles);
    }

    public boolean hasPassword() {
        return passwordHash != null;
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    public boolean isStaff() {
        return roles.stream().anyMatch(Role.STAFF_ROLES::contains);
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    /**
     * Counts a wrong password. Reaching {@code maxAttempts} locks the account for {@code lockDuration}
     * and starts a fresh count.
     *
     * @return true when this failure locked the account
     */
    public boolean recordFailedLogin(Instant now, int maxAttempts, Duration lockDuration) {
        failedLoginAttempts++;
        if (failedLoginAttempts >= maxAttempts) {
            lockedUntil = now.plus(lockDuration);
            failedLoginAttempts = 0;
            return true;
        }
        return false;
    }

    public void recordSuccessfulLogin(Instant now) {
        failedLoginAttempts = 0;
        lockedUntil = null;
        lastLoginAt = now;
    }

    public void markEmailVerified(Instant now) {
        if (emailVerifiedAt == null) {
            emailVerifiedAt = now;
        }
        if (status == UserStatus.PENDING_VERIFICATION) {
            status = UserStatus.ACTIVE;
        }
    }

    public void changePassword(String newPasswordHash, Instant now) {
        passwordHash = Objects.requireNonNull(newPasswordHash);
        passwordChangedAt = now;
        failedLoginAttempts = 0;
        lockedUntil = null;
    }

    public void linkGoogleAccount(String subject, Instant now) {
        googleSubject = Objects.requireNonNull(subject);
        markEmailVerified(now);
    }

    public void updateProfile(String newFullName, String newPhone) {
        fullName = Objects.requireNonNull(newFullName).strip();
        phone = newPhone;
    }

    public void updateMarketingConsent(boolean optIn, Instant now) {
        marketingOptIn = optIn;
        marketingConsentUpdatedAt = now;
    }

    public void block(String reason) {
        status = UserStatus.BLOCKED;
        blockedReason = reason;
    }

    public void unblock() {
        status = isEmailVerified() || !hasPassword() ? UserStatus.ACTIVE : UserStatus.PENDING_VERIFICATION;
        blockedReason = null;
    }

    public void replaceRoles(Collection<Role> newRoles) {
        roles.clear();
        roles.addAll(newRoles);
    }

    public void grantRole(Role role) {
        roles.add(role);
    }

    /**
     * Irreversibly removes personal data while keeping the row (and its id) so orders and payments stay
     * attributable for accounting.
     */
    public void anonymise(Instant now) {
        email = "deleted-" + getPublicId() + "@" + DELETED_EMAIL_DOMAIN;
        fullName = DELETED_NAME;
        phone = null;
        passwordHash = null;
        googleSubject = null;
        marketingOptIn = false;
        marketingConsentUpdatedAt = now;
        blockedReason = null;
        failedLoginAttempts = 0;
        lockedUntil = null;
        status = UserStatus.DELETED;
        deletedAt = now;
    }
}
