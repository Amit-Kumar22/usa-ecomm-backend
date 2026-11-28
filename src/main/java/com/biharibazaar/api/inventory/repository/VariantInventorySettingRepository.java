package com.biharibazaar.api.inventory.repository;

import com.biharibazaar.api.inventory.domain.VariantInventorySetting;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VariantInventorySettingRepository extends JpaRepository<VariantInventorySetting, Long> {
}
