package com.biharibazaar.api.user.repository;

import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.domain.UserStatus;
import jakarta.persistence.criteria.Join;
import org.springframework.data.jpa.domain.Specification;

import java.util.Locale;

/**
 * Composable filters for the admin user listing.
 */
public final class UserSpecifications {

    private UserSpecifications() {
    }

    /**
     * Case-insensitive substring match on email, full name or phone.
     */
    public static Specification<User> matchesText(String query) {
        if (query == null || query.isBlank()) {
            return null;
        }
        String like = "%" + escapeLike(query.strip().toLowerCase(Locale.ROOT)) + "%";
        return (root, cq, cb) -> cb.or(
                cb.like(cb.lower(root.get("email")), like, '\\'),
                cb.like(cb.lower(root.get("fullName")), like, '\\'),
                cb.like(root.get("phone"), like, '\\'));
    }

    public static Specification<User> hasStatus(UserStatus status) {
        return status == null ? null : (root, cq, cb) -> cb.equal(root.get("status"), status);
    }

    /**
     * Excludes anonymised accounts unless the caller explicitly filters for them.
     */
    public static Specification<User> notDeletedUnless(UserStatus requestedStatus) {
        return requestedStatus == UserStatus.DELETED
                ? null
                : (root, cq, cb) -> cb.notEqual(root.get("status"), UserStatus.DELETED);
    }

    public static Specification<User> hasRole(Role role) {
        if (role == null) {
            return null;
        }
        return (root, cq, cb) -> {
            cq.distinct(true);
            Join<User, Role> roles = root.join("roles");
            return cb.equal(roles, role);
        };
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
