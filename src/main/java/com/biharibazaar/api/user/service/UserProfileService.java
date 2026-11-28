package com.biharibazaar.api.user.service;

import com.biharibazaar.api.user.dto.AccountDeletionRequest;
import com.biharibazaar.api.user.dto.MarketingConsentRequest;
import com.biharibazaar.api.user.dto.UpdateProfileRequest;
import com.biharibazaar.api.user.dto.UserProfileResponse;

/**
 * Self-service profile operations for the authenticated user.
 */
public interface UserProfileService {

    UserProfileResponse getProfile(String userPublicId);

    UserProfileResponse updateProfile(String userPublicId, UpdateProfileRequest request);

    UserProfileResponse updateMarketingConsent(String userPublicId, MarketingConsentRequest request);

    /**
     * Deletes the account the GDPR/CCPA way: personal data in the user row and address book is
     * irreversibly anonymised, all sessions end, and the row itself is kept so orders and payments stay
     * intact for accounting.
     */
    void deleteAccount(String userPublicId, AccountDeletionRequest request);
}
