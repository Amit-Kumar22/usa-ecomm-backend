package com.biharibazaar.api.pricealert.service;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Looks for price drops, whether staff changed a price or a sale started.
 */
@Component
@RequiredArgsConstructor
public class PriceAlertJobs {

    private final PriceAlertService service;

    @Scheduled(fixedDelayString = "${app.price-alert.check-every:PT15M}", initialDelayString = "PT1M")
    @SchedulerLock(name = "priceAlert.notifyDrops", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
    public void notifyDrops() {
        service.notifyDrops();
    }
}
