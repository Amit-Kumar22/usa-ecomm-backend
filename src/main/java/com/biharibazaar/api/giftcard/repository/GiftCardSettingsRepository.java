package com.biharibazaar.api.giftcard.repository;

import com.biharibazaar.api.giftcard.domain.GiftCardSettings;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GiftCardSettingsRepository extends JpaRepository<GiftCardSettings, Long> {
}
