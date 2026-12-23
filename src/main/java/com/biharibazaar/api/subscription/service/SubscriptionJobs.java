package com.biharibazaar.api.subscription.service;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SubscriptionJobs {

    private final BoxMaker boxMaker;

    @Scheduled(fixedDelayString = "${app.subscription.check-every:PT1H}", initialDelayString = "PT3M")
    @SchedulerLock(name = "subscription.prepareBoxes", lockAtMostFor = "PT30M", lockAtLeastFor = "PT10S")
    public void prepareBoxes() {
        boxMaker.prepareDue();
    }
}
