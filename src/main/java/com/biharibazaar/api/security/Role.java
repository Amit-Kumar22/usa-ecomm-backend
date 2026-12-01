package com.biharibazaar.api.security;

import java.util.EnumSet;
import java.util.Set;

/**
 * Platform roles, mirrored by the seeded {@code roles} table. Spring Security authorities are the
 * names prefixed with {@code ROLE_}, so use {@code hasRole('ADMIN')} in {@code @PreAuthorize}.
 */
public enum Role {
    CUSTOMER,
    ADMIN,
    SUPER_ADMIN,
    WAREHOUSE_STAFF,
    SUPPORT;

    /**
     * Roles that make an account a staff account (anything beyond shopping).
     */
    public static final Set<Role> STAFF_ROLES = EnumSet.of(ADMIN, SUPER_ADMIN, WAREHOUSE_STAFF, SUPPORT);

    /**
     * Roles a SUPER_ADMIN may grant through the API. SUPER_ADMIN itself is only ever created by the
     * startup bootstrap.
     */
    public static final Set<Role> ASSIGNABLE_ROLES = EnumSet.of(CUSTOMER, ADMIN, WAREHOUSE_STAFF, SUPPORT);

    public static final String HAS_WAREHOUSE = "hasAnyRole('WAREHOUSE_STAFF','ADMIN','SUPER_ADMIN')";
    public static final String HAS_ADMIN = "hasAnyRole('ADMIN','SUPER_ADMIN')";
    public static final String HAS_SUPER_ADMIN = "hasRole('SUPER_ADMIN')";
    public static final String HAS_ADMIN_OR_SUPPORT = "hasAnyRole('ADMIN','SUPER_ADMIN','SUPPORT')";
}
