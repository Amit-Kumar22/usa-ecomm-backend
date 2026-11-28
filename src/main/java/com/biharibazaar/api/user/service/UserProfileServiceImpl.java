package com.biharibazaar.api.user.service;

import com.biharibazaar.api.common.error.BusinessRuleException;
import com.biharibazaar.api.common.error.ErrorCode;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.Address;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.domain.UserAccessRevokedEvent;
import com.biharibazaar.api.user.dto.AccountDeletionRequest;
import com.biharibazaar.api.user.dto.MarketingConsentRequest;
import com.biharibazaar.api.user.dto.UpdateProfileRequest;
import com.biharibazaar.api.user.dto.UserProfileResponse;
import com.biharibazaar.api.user.mapper.UserMapper;
import com.biharibazaar.api.user.repository.AddressRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserProfileServiceImpl implements UserProfileService {

    private final UserLookup userLookup;
    private final UserMapper userMapper;
    private final AddressRepository addressRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(String userPublicId) {
        return userMapper.toProfile(userLookup.requireActiveCaller(userPublicId));
    }

    @Override
    @Transactional
    public UserProfileResponse updateProfile(String userPublicId, UpdateProfileRequest request) {
        User user = userLookup.requireActiveCaller(userPublicId);
        user.updateProfile(request.fullName(), request.phone());
        return userMapper.toProfile(user);
    }

    @Override
    @Transactional
    public UserProfileResponse updateMarketingConsent(String userPublicId, MarketingConsentRequest request) {
        User user = userLookup.requireActiveCaller(userPublicId);
        user.updateMarketingConsent(request.optIn(), Instant.now(clock));
        return userMapper.toProfile(user);
    }

    @Override
    @Transactional
    public void deleteAccount(String userPublicId, AccountDeletionRequest request) {
        User user = userLookup.requireActiveCaller(userPublicId);
        if (user.getRoles().contains(Role.SUPER_ADMIN)) {
            throw new BusinessRuleException("A SUPER_ADMIN account cannot be deleted through self-service.");
        }
        if (user.hasPassword()) {
            String currentPassword = request == null ? null : request.currentPassword();
            if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
                throw new BusinessRuleException(ErrorCode.CURRENT_PASSWORD_INCORRECT,
                        "The current password is incorrect.");
            }
        }
        Instant now = Instant.now(clock);
        for (Address address : addressRepository.findByUser(user)) {
            address.anonymise(now);
        }
        eventPublisher.publishEvent(new UserAccessRevokedEvent(user, UserAccessRevokedEvent.Cause.DELETED));
        user.anonymise(now);
        log.info("Account {} deleted and anonymised at the user's request", user.getPublicId());
    }
}
