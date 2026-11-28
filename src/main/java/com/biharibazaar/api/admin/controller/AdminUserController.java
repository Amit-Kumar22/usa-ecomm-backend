package com.biharibazaar.api.admin.controller;

import com.biharibazaar.api.admin.dto.AdminUserFilter;
import com.biharibazaar.api.admin.dto.AdminUserResponse;
import com.biharibazaar.api.admin.dto.BlockUserRequest;
import com.biharibazaar.api.admin.dto.CreateStaffUserRequest;
import com.biharibazaar.api.admin.dto.UpdateUserRolesRequest;
import com.biharibazaar.api.admin.service.AdminUserService;
import com.biharibazaar.api.common.web.ApiPaths;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.security.CurrentUser;
import com.biharibazaar.api.security.Role;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@Tag(name = "Admin: users", description = "Customer and staff account management")
@RestController
@RequestMapping(ApiPaths.ADMIN + "/users")
@RequiredArgsConstructor
@ApiResponses({
        @ApiResponse(responseCode = "401", description = "Not authenticated"),
        @ApiResponse(responseCode = "403", description = "Insufficient role")
})
public class AdminUserController {

    private final AdminUserService adminUserService;

    @Operation(summary = "Search users", description = "Roles: ADMIN, SUPER_ADMIN, SUPPORT. "
            + "Sortable by createdAt, email, fullName, lastLoginAt, status.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Page of users"),
            @ApiResponse(responseCode = "400", description = "Unsupported sort or filter")
    })
    @GetMapping
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public PageResponse<AdminUserResponse> search(
            @Valid @ParameterObject AdminUserFilter filter,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        return adminUserService.search(filter, pageable);
    }

    @Operation(summary = "Get a user", description = "Roles: ADMIN, SUPER_ADMIN, SUPPORT.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @GetMapping("/{userId}")
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public AdminUserResponse get(@PathVariable String userId) {
        return adminUserService.get(userId);
    }

    @Operation(summary = "Create a staff user",
            description = "Role: SUPER_ADMIN. Grants ADMIN, WAREHOUSE_STAFF and/or SUPPORT and emails a 72-hour invitation link.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created; invitation sent"),
            @ApiResponse(responseCode = "400", description = "Validation failed or role not assignable"),
            @ApiResponse(responseCode = "409", description = "EMAIL_ALREADY_REGISTERED")
    })
    @PostMapping
    @PreAuthorize(Role.HAS_SUPER_ADMIN)
    public ResponseEntity<AdminUserResponse> createStaff(@Valid @RequestBody CreateStaffUserRequest request) {
        AdminUserResponse created = adminUserService.createStaff(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{id}").buildAndExpand(created.publicId()).toUri())
                .body(created);
    }

    @Operation(summary = "Block a user", description = "Roles: ADMIN, SUPER_ADMIN (staff targets need SUPER_ADMIN). "
            + "Signs the user out everywhere.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Blocked"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @PostMapping("/{userId}/block")
    @PreAuthorize(Role.HAS_ADMIN)
    public AdminUserResponse block(@PathVariable String userId, @Valid @RequestBody BlockUserRequest request) {
        return adminUserService.block(CurrentUser.publicId(), userId, request.reason());
    }

    @Operation(summary = "Unblock a user", description = "Roles: ADMIN, SUPER_ADMIN (staff targets need SUPER_ADMIN).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Unblocked"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @PostMapping("/{userId}/unblock")
    @PreAuthorize(Role.HAS_ADMIN)
    public AdminUserResponse unblock(@PathVariable String userId) {
        return adminUserService.unblock(CurrentUser.publicId(), userId);
    }

    @Operation(summary = "Replace a user's roles",
            description = "Role: SUPER_ADMIN. SUPER_ADMIN cannot be granted or removed. Ends the user's sessions.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Roles updated"),
            @ApiResponse(responseCode = "400", description = "Role not assignable"),
            @ApiResponse(responseCode = "404", description = "Not found")
    })
    @PutMapping("/{userId}/roles")
    @PreAuthorize(Role.HAS_SUPER_ADMIN)
    public AdminUserResponse updateRoles(@PathVariable String userId, @Valid @RequestBody UpdateUserRolesRequest request) {
        return adminUserService.updateRoles(CurrentUser.publicId(), userId, request);
    }
}
