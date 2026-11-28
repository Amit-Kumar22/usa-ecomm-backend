package com.biharibazaar.api.inventory.config;

import com.biharibazaar.api.inventory.domain.Warehouse;
import com.biharibazaar.api.inventory.domain.WarehouseType;
import com.biharibazaar.api.inventory.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Creates the ORIGIN warehouse from {@code app.inventory.origin-warehouse} (ORIGIN_WAREHOUSE_* env vars)
 * when no warehouse with that code exists. Idempotent: an existing warehouse is never modified, so later
 * edits made through the admin API are kept.
 */
@Slf4j
@Component
@Order(10)
@RequiredArgsConstructor
public class OriginWarehouseBootstrap implements ApplicationRunner {

    private final InventoryProperties properties;
    private final WarehouseRepository warehouseRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        InventoryProperties.OriginWarehouse config = properties.originWarehouse();
        if (!config.configured()) {
            log.warn("ORIGIN_WAREHOUSE_CODE is not set; no origin warehouse is bootstrapped");
            return;
        }
        String code = config.code().strip().toUpperCase(Locale.ROOT);
        if (warehouseRepository.findByCode(code).isPresent()) {
            return;
        }
        Warehouse warehouse = warehouseRepository.save(new Warehouse(code, WarehouseType.ORIGIN,
                new Warehouse.WarehouseDetails(config.name(), config.addressLine1(), config.addressLine2(), config.city(),
                        config.region(), config.postalCode(), config.countryCode(), config.timeZone(),
                        config.contactName(), config.contactPhone(), config.contactEmail())));
        log.info("Created origin warehouse {} ({})", warehouse.getCode(), warehouse.getPublicId());
    }
}
