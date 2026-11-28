package com.biharibazaar.api.admin.service;

import com.biharibazaar.api.admin.dto.AdminUserFilter;
import com.biharibazaar.api.admin.dto.AdminUserResponse;
import com.biharibazaar.api.admin.dto.CreateStaffUserRequest;
import com.biharibazaar.api.admin.dto.UpdateUserRolesRequest;
import com.biharibazaar.api.admin.mapper.AdminUserMapper;
import com.biharibazaar.api.auth.domain.PasswordResetToken;
import com.biharibazaar.api.auth.service.PasswordResetService;
import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ConflictException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.common.error.FieldErrorItem;
import com.biharibazaar.api.common.error.ForbiddenException;
import com.biharibazaar.api.common.error.ValidationException;
import com.biharibazaar.api.common.tx.AfterCommit;
import com.biharibazaar.api.common.web.PageResponse;
import com.biharibazaar.api.common.web.SortWhitelist;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.domain.UserAccessRevokedEvent;
import com.biharibazaar.api.user.domain.UserStatus;
import com.biharibazaar.api.user.repository.UserRepository;
import com.biharibazaar.api.user.repository.UserSpecifications;
import com.biharibazaar.api.user.service.UserLookup;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUserServiceImpl implements AdminUserService {

    private static final Set<String> SORTABLE = Set.of("createdAt", "email", "fullName", "lastLoginAt", "status");
    private static final Set<Role> STAFF_CREATABLE = EnumSet.of(Role.ADMIN, Role.WAREHOUSE_STAFF, Role.SUPPORT);

    private final UserRepository userRepository;
    private final UserLookup userLookup;
    private final AdminUserMapper mapper;
    private final PasswordResetService passwordResetService;
    private final NotificationService notificationService;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public PageResponse<AdminUserResponse> search(AdminUserFilter filter, Pageable pageable) {
        SortWhitelist.require(pageable.getSort(), SORTABLE);
        Specification<User> specification = Specification.allOf(
                UserSpecifications.matchesText(filter.q()),
                UserSpecifications.hasStatus(filter.status()),
                UserSpecifications.notDeletedUnless(filter.status()),
                UserSpecifications.hasRole(filter.role()));
        return PageResponse.of(userRepository.findAll(specification, pageable), mapper::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    @PreAuthorize(Role.HAS_ADMIN_OR_SUPPORT)
    public AdminUserResponse get(String userPublicId) {
        return mapper.toResponse(userLookup.requireByPublicId(userPublicId));
    }

    @Override
    @Transactional
    @PreAuthorize(Role.HAS_ADMIN)
    public AdminUserResponse block(String actorPublicId, String userPublicId, String reason) {
        User actor = userLookup.requireActiveCaller(actorPublicId);
        User target = userLookup.requireByPublicId(userPublicId);
        requireManageable(actor, target);
        if (target.getStatus() == UserStatus.DELETED) {
            throw new BusinessRuleException("A deleted account cannot be blocked.");
        }
        if (target.getStatus() != UserStatus.BLOCKED) {
            target.block(reason);
            eventPublisher.publishEvent(new UserAccessRevokedEvent(target, UserAccessRevokedEvent.Cause.BLOCKED));
            log.info("User {} blocked by {}", target.getPublicId(), actor.getPublicId());
        }
        return mapper.toResponse(target);
    }

    @Override
    @Transactional
    @PreAuthorize(Role.HAS_ADMIN)
    public AdminUserResponse unblock(String actorPublicId, String userPublicId) {
        User actor = userLookup.requireActiveCaller(actorPublicId);
        User target = userLookup.requireByPublicId(userPublicId);
        requireManageable(actor, target);
        if (target.getStatus() == UserStatus.BLOCKED) {
            target.unblock();
            log.info("User {} unblocked by {}", target.getPublicId(), actor.getPublicId());
        }
        return mapper.toResponse(target);
    }

    @Override
    @Transactional
    @PreAuthorize(Role.HAS_SUPER_ADMIN)
    public AdminUserResponse updateRoles(String actorPublicId, String userPublicId, UpdateUserRolesRequest request) {
        User actor = userLookup.requireActiveCaller(actorPublicId);
        User target = userLookup.requireByPublicId(userPublicId);
        if (actor.equals(target)) {
            throw new ForbiddenException("You cannot change your own roles.");
        }
        if (target.getRoles().contains(Role.SUPER_ADMIN)) {
            throw new ForbiddenException("The roles of a SUPER_ADMIN cannot be changed.");
        }
        if (target.getStatus() == UserStatus.DELETED) {
            throw new BusinessRuleException("A deleted account cannot be given roles.");
        }
        requireAssignable(request.roles(), Role.ASSIGNABLE_ROLES);
        if (!target.getRoles().equals(request.roles())) {
            target.replaceRoles(request.roles());
            eventPublisher.publishEvent(new UserAccessRevokedEvent(target, UserAccessRevokedEvent.Cause.ROLES_CHANGED));
            log.info("Roles of user {} set to {} by {}", target.getPublicId(), request.roles(), actor.getPublicId());
        }
        return mapper.toResponse(target);
    }

    @Override
    @Transactional
    @PreAuthorize(Role.HAS_SUPER_ADMIN)
    public AdminUserResponse createStaff(CreateStaffUserRequest request) {
        requireAssignable(request.roles(), STAFF_CREATABLE);
        String email = User.normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException(ErrorCode.EMAIL_ALREADY_REGISTERED, "An account with this email already exists.");
        }
        User staff = userRepository.save(User.createStaff(email, request.fullName(), request.phone(), request.roles()));
        PasswordResetService.IssuedLink invite = passwordResetService.issue(staff, PasswordResetToken.Purpose.INVITE, null);
        NotificationService.Recipient recipient = new NotificationService.Recipient(staff.getEmail(), staff.getFullName());
        AfterCommit.run(() -> notificationService.sendStaffInvitation(recipient, invite.token(), invite.validity()));
        log.info("Staff user {} created with roles {}", staff.getPublicId(), request.roles());
        return mapper.toResponse(staff);
    }

    /**
     * Self-management and SUPER_ADMIN targets are always refused; staff targets need a SUPER_ADMIN actor.
     */
    private static void requireManageable(User actor, User target) {
        if (actor.equals(target)) {
            throw new ForbiddenException("You cannot change the status of your own account.");
        }
        if (target.getRoles().contains(Role.SUPER_ADMIN)) {
            throw new ForbiddenException("A SUPER_ADMIN account cannot be blocked or unblocked.");
        }
        if (target.isStaff() && !actor.getRoles().contains(Role.SUPER_ADMIN)) {
            throw new ForbiddenException("Only a SUPER_ADMIN can manage staff accounts.");
        }
    }

    private static void requireAssignable(Set<Role> requested, Set<Role> allowed) {
        List<Role> refused = requested.stream().filter(role -> !allowed.contains(role)).sorted().toList();
        if (!refused.isEmpty()) {
            throw new ValidationException("One or more roles cannot be assigned.",
                    List.of(new FieldErrorItem("roles", "Not assignable: " + refused + ". Allowed: "
                            + allowed.stream().sorted().toList(), "AssignableRole")));
        }
    }
}
