package com.biharibazaar.api.preorder.service;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class PreorderJobs {

    private final PreorderAllocator allocator;

    @Scheduled(fixedDelayString = "${app.preorder.allocate-every:PT15M}", initialDelayString = "PT2M")
    @SchedulerLock(name = "preorder.allocate", lockAtMostFor = "PT10M", lockAtLeastFor = "PT10S")
    public void allocate() {
        allocator.allocateWaiting();
    }
}
