package com.biharibazaar.api.admin.service;

import com.biharibazaar.api.admin.dto.AdminUserFilter;
import com.biharibazaar.api.admin.dto.AdminUserResponse;
import com.biharibazaar.api.admin.dto.CreateStaffUserRequest;
import com.biharibazaar.api.admin.dto.UpdateUserRolesRequest;
import com.biharibazaar.api.common.web.PageResponse;
import org.springframework.data.domain.Pageable;

/**
 * Staff-facing user management. Authorization rules beyond {@code @PreAuthorize}:
 * <ul>
 *     <li>Nobody can block, unblock or change the roles of their own account.</li>
 *     <li>SUPER_ADMIN accounts cannot be blocked or re-roled through the API.</li>
 *     <li>Only a SUPER_ADMIN can block or unblock staff accounts; ADMIN can manage customers.</li>
 *     <li>Only a SUPER_ADMIN can create staff or change roles, and SUPER_ADMIN is never assignable.</li>
 * </ul>
 */
public interface AdminUserService {

    PageResponse<AdminUserResponse> search(AdminUserFilter filter, Pageable pageable);

    AdminUserResponse get(String userPublicId);

    AdminUserResponse block(String actorPublicId, String userPublicId, String reason);

    AdminUserResponse unblock(String actorPublicId, String userPublicId);

    AdminUserResponse updateRoles(String actorPublicId, String userPublicId, UpdateUserRolesRequest request);

    AdminUserResponse createStaff(CreateStaffUserRequest request);
}
