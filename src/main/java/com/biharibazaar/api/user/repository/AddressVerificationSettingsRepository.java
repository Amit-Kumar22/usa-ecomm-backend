package com.biharibazaar.api.user.repository;

import com.biharibazaar.api.user.domain.AddressVerificationSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AddressVerificationSettingsRepository extends JpaRepository<AddressVerificationSettings, Long> {
}
