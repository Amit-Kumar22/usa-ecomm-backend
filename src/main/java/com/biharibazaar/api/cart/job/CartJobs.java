package com.biharibazaar.api.cart.job;

import com.biharibazaar.api.cart.service.CartService;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CartJobs {

    private final CartService cartService;

    @Scheduled(cron = "${app.cart.purge-cron}", zone = "UTC")
    @SchedulerLock(name = "cart.purgeIdleGuestCarts", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purgeIdleGuestCarts() {
        cartService.purgeIdleGuestCarts();
    }
}
