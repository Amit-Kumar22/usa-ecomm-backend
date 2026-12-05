package com.biharibazaar.api.cart.job;

import com.biharibazaar.api.cart.service.CartReminderService;
import com.biharibazaar.api.cart.service.CartService;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CartJobs {

    private final CartService cartService;
    private final CartReminderService reminderService;

    @Scheduled(cron = "${app.cart.purge-cron}", zone = "UTC")
    @SchedulerLock(name = "cart.purgeIdleGuestCarts", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    public void purgeIdleGuestCarts() {
        cartService.purgeIdleGuestCarts();
    }

    @Scheduled(cron = "${app.cart.reminder.cron}", zone = "UTC")
    @SchedulerLock(name = "cart.remindAbandonedCarts", lockAtMostFor = "PT20M", lockAtLeastFor = "PT1M")
    public void remindAbandonedCarts() {
        reminderService.remindAbandonedCarts();
    }
}
