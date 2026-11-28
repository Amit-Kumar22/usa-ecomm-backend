package com.biharibazaar.api.inventory.service;

import com.biharibazaar.api.inventory.config.InventoryProperties;
import com.biharibazaar.api.inventory.domain.StockBatch;
import com.biharibazaar.api.inventory.repository.InventoryReportRepository;
import com.biharibazaar.api.inventory.repository.StockBatchRepository;
import com.biharibazaar.api.notification.InventoryAlert;
import com.biharibazaar.api.notification.NotificationService;
import com.biharibazaar.api.security.Role;
import com.biharibazaar.api.user.domain.User;
import com.biharibazaar.api.user.domain.UserStatus;
import com.biharibazaar.api.user.repository.UserRepository;
import com.biharibazaar.api.user.repository.UserSpecifications;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds and sends the daily low-stock and near-expiry digest.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryAlertService {

    static final int MAX_ROWS = 200;

    private final InventoryReportRepository reportRepository;
    private final StockBatchRepository batchRepository;
    private final UserRepository userRepository;
    private final VariantDirectory variants;
    private final SellabilityPolicy sellabilityPolicy;
    private final NotificationService notificationService;
    private final InventoryProperties properties;

    @Transactional(readOnly = true)
    public InventoryAlert buildAlert() {
        LocalDate today = sellabilityPolicy.today();
        List<InventoryAlert.LowStockItem> lowStock = reportRepository.stock(null, true, sellabilityPolicy.cutoffDate(),
                        properties.defaultLowStockThreshold(), MAX_ROWS, 0).stream()
                .map(row -> new InventoryAlert.LowStockItem(row.sku(), row.productName(), row.variantName(), row.sellable(),
                        row.lowStockThreshold()))
                .toList();
        List<StockBatch> expiring = batchRepository.findNearExpiry(today.plusDays(properties.nearExpiryDays()),
                PageRequest.of(0, MAX_ROWS)).getContent();
        Map<Long, VariantDirectory.VariantInfo> info = variants.byIds(expiring.stream().map(StockBatch::getVariantId)
                .distinct().toList());
        List<InventoryAlert.ExpiringBatch> nearExpiry = expiring.stream()
                .filter(batch -> batch.free() > 0)
                .map(batch -> {
                    VariantDirectory.VariantInfo v = info.get(batch.getVariantId());
                    return new InventoryAlert.ExpiringBatch(v == null ? null : v.sku(), v == null ? null : v.productName(),
                            batch.getBatchNo(), batch.getExpiryDate(), ChronoUnit.DAYS.between(today, batch.getExpiryDate()),
                            batch.free());
                })
                .toList();
        return new InventoryAlert(today, lowStock, nearExpiry);
    }

    /**
     * @return number of recipients emailed (0 when there is nothing to report)
     */
    @Transactional(readOnly = true)
    public int sendDailyAlert() {
        InventoryAlert alert = buildAlert();
        if (alert.isEmpty()) {
            log.info("Inventory alert: nothing to report");
            return 0;
        }
        List<NotificationService.Recipient> recipients = recipients();
        recipients.forEach(recipient -> notificationService.sendInventoryAlert(recipient, alert));
        log.info("Inventory alert sent to {} recipient(s): {} low stock, {} near expiry", recipients.size(),
                alert.lowStock().size(), alert.nearExpiry().size());
        return recipients.size();
    }

    private List<NotificationService.Recipient> recipients() {
        List<String> configured = properties.alertRecipients().stream().filter(email -> !email.isBlank()).toList();
        if (!configured.isEmpty()) {
            return configured.stream().map(email -> new NotificationService.Recipient(email.strip(), null)).toList();
        }
        Map<String, NotificationService.Recipient> admins = new LinkedHashMap<>();
        for (Role role : List.of(Role.SUPER_ADMIN, Role.ADMIN)) {
            Specification<User> spec = Specification.allOf(UserSpecifications.hasRole(role),
                    UserSpecifications.hasStatus(UserStatus.ACTIVE));
            userRepository.findAll(spec).forEach(user ->
                    admins.putIfAbsent(user.getEmail(), new NotificationService.Recipient(user.getEmail(), user.getFullName())));
        }
        return List.copyOf(admins.values());
    }
}
